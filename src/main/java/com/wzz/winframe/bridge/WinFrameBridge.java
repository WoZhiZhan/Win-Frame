package com.wzz.winframe.bridge;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.lang3.ArrayUtils;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.CursorShape;
import com.wzz.winframe.bridge.WFAbstractWindow.SurfaceGeometry;
import com.wzz.winframe.desktop.RawDesktopEntry;
import com.wzz.winframe.render.WindowFramebuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * WinFrame 核心桥接类（对应原版 WaylandCraftBridge）。
 *
 * Windows 版与原版的核心差异：
 * <ul>
 *   <li>加载 waylandcraft.dll（而非 libwaylandcraft.so）</li>
 *   <li>不依赖 EGL；init() 的 eglDisplay 参数传 0</li>
 *   <li>{@code socket()} 返回空串 → Windows 模式标志</li>
 *   <li>无 DMA-BUF，所有缓冲区走 SHM（PrintWindow DIB）路径</li>
 *   <li>scancode 不需要 +8 偏移（仅 Wayland 平台需要）</li>
 * </ul>
 */
public class WinFrameBridge {

    // ── 实例字段 ──────────────────────────────────────────────────────────────

    private long instance;
    private int captureFrameCounter = 0;
    /** 窗口截图间隔（帧）：每 N 帧截一次，降低 PrintWindow 开销。2 = ~30fps 更新。 */
    private static final int CAPTURE_INTERVAL = 1;  // 诊断：暂设1每帧截，排除限频

    private ArrayList<WFToplevel>       toplevels    = new ArrayList<>();
    private ArrayList<WFPopup>          popups       = new ArrayList<>();
    private ArrayList<WFSurface>        surfaces     = new ArrayList<>();
    private ArrayList<WindowFramebuffer> framebuffers = new ArrayList<>();

    /** 焦点顺序（最后一个 = 最近获得焦点的窗口） */
    private LinkedList<WFToplevel> focusOrder = new LinkedList<>();

    /** 本帧新出现（首次 mapped）的顶层窗口 */
    private ArrayList<WFToplevel> newToplevels = new ArrayList<>();

    @Nullable
    private Integer lastMoveRequestSerial  = null;
    @Nullable
    private ResizeRequest lastResizeRequest = null;

    static {
        InputStream is = WinFrameBridge.class.getResourceAsStream("/assets/winframe/natives/winframe.dll");
        if (is != null) {
            try {
                byte[] data = is.readAllBytes();
                is.close();

                File dir = new File(System.getProperty("java.io.tmpdir"), "winframe");
                dir.mkdirs();
                File dll = new File(dir, "winframe2.dll");
                try (FileOutputStream fos = new FileOutputStream(dll)) { fos.write(data); }

                System.load(dll.getAbsolutePath());
                WinFrame.LOGGER.info("[WinFrame] Loaded native library from jar: {}", dll.getAbsolutePath());
                Runtime.getRuntime().addShutdownHook(new Thread(WinFrameBridge::inj_shutdown_all));
                // 解压 hook dll（注入目标进程用），并把路径告诉 native
                extractHookDll();
            } catch (IOException e) {
                WinFrame.LOGGER.error("[WinFrame] Failed to extract native library from jar", e);
            }
        }
    }

    private static volatile boolean shutdownDone = false;

    public static synchronized void shutdownAllSafe() {
        if (shutdownDone) return;
        shutdownDone = true;
        try {
            inj_shutdown_all();   // 解除对其它进程的注入
        } catch (Throwable t) {
            WinFrame.LOGGER.error("[WinFrame] inj_shutdown_all failed", t);
        }
        try {
            if (WinFrame.instance.bridge != null) WinFrame.instance.bridge.shutdown();   // destroy(instance)
        } catch (Throwable t) {
            WinFrame.LOGGER.error("[WinFrame] shutdown failed", t);
        }
    }

    /** 解压 winframe_hook.dll 到磁盘并把路径传给 native（注入用）。 */
    private static void extractHookDll() {
        try {
            InputStream is = WinFrameBridge.class.getResourceAsStream("/assets/winframe/natives/winframe_hook.dll");
            if (is == null) {
                WinFrame.LOGGER.warn("[WinFrame] winframe_hook.dll not found in jar; game-input injection disabled");
                return;
            }
            byte[] data = is.readAllBytes();
            is.close();

            File dir = new File(System.getProperty("java.io.tmpdir"), "winframe");
            dir.mkdirs();
            File dll = new File(dir, "winframe_hook2.dll");

            for (int attempt = 0; attempt < 5; attempt++) {
                try {
                    // 如果文件存在，先尝试删除
                    if (dll.exists()) {
                        boolean deleted = dll.delete();
                        if (!deleted) {
                            // 删不掉（被占用），用新名字
                            String newName = String.format("winframe_hook_%d.dll", System.nanoTime());
                            dll = new File(dir, newName);
                            WinFrame.LOGGER.info("[WinFrame] Original file locked, using: {}", newName);
                        }
                    }

                    // 写入
                    try (FileOutputStream fos = new FileOutputStream(dll)) {
                        fos.write(data);
                    }

                    // 注册退出时删除
                    dll.deleteOnExit();

                    setHookDllPath(dll.getAbsolutePath());
                    WinFrame.LOGGER.info("[WinFrame] hook dll ready: {}", dll.getAbsolutePath());
                    return;  // 成功，退出重试循环

                } catch (IOException e) {
                    if (attempt == 4) {
                        throw e;  // 最后一次还失败就抛出
                    }
                    WinFrame.LOGGER.warn("[WinFrame] Attempt {} failed, retrying...", attempt + 1);
                    try { Thread.sleep(200); } catch (InterruptedException ignored) {}
                }
            }

        } catch (Throwable t) {
            WinFrame.LOGGER.error("[WinFrame] Failed to extract hook dll", t);
        }
    }

    // ── 构造 & 工厂 ───────────────────────────────────────────────────────────

    private WinFrameBridge(long instanceHandle) {
        this.instance = instanceHandle;
    }

    /**
     * 启动 WinFrame native 实例。
     * Windows 版不需要 EGL display，传 0 即可。
     */
    public static WinFrameBridge start() {
        // GLFW.Functions.GetProcAddress 在 Forge 1.20.1 (LWJGL 3) 中可用
        long procAddr = GLFW.Functions.GetProcAddress;
        long handle   = init(procAddr, 0L);
        if (handle == 0) {
            throw new RuntimeException("[WinFrame] Native init() returned null handle!");
        }
        return new WinFrameBridge(handle);
    }

    // ── 窗口对象管理 ──────────────────────────────────────────────────────────

    protected WFToplevel getOrCreateToplevel(long handle) {
        for (WFToplevel t : toplevels) {
            if (t.getHandle() == handle) return t;
        }
        WFToplevel toplevel = new WFToplevel(handle);

        long surfHandle = toplevelSurface(instance, handle);
        toplevel.surface = getOrCreateSurface(surfHandle);

        toplevels.add(toplevel);
        return toplevel;
    }

    public WFToplevel[] getNewToplevels() {
        WFToplevel[] arr = newToplevels.toArray(WFToplevel[]::new);
        newToplevels.clear();
        return arr;
    }

    protected WFPopup getOrCreatePopup(long handle) {
        for (WFPopup p : popups) {
            if (p.getHandle() == handle) return p;
        }
        WFPopup popup = new WFPopup(handle);

        long surfHandle = popupSurface(instance, handle);
        popup.surface   = getOrCreateSurface(surfHandle);
        popup.parentHandle = popupParent(instance, handle);

        popups.add(popup);
        return popup;
    }

    protected WFSurface getOrCreateSurface(long handle) {
        for (WFSurface s : surfaces) {
            if (s.getHandle() == handle) return s;
        }
        WFSurface surface = new WFSurface(handle);
        surfaces.add(surface);
        return surface;
    }

    // ── 生命周期管理 ──────────────────────────────────────────────────────────

    private void deleteNonExistingToplevels(long[] remaining) {
        ArrayList<WFToplevel> keep = new ArrayList<>();
        for (WFToplevel t : toplevels) {
            if (ArrayUtils.contains(remaining, t.getHandle())) {
                keep.add(t);
            } else {
                freeToplevel(instance, t.takeHandle());
            }
        }
        toplevels = keep;
    }

    private void deleteNonExistingPopups(long[] remaining) {
        ArrayList<WFPopup> keep = new ArrayList<>();
        for (WFPopup p : popups) {
            if (ArrayUtils.contains(remaining, p.getHandle())) {
                keep.add(p);
            } else {
                freePopup(instance, p.takeHandle());
            }
        }
        popups = keep;
    }

    private void deleteUnvisitedSurfaces() {
        ArrayList<WFSurface> keep = new ArrayList<>();
        for (WFSurface s : surfaces) {
            if (s.visited) {
                keep.add(s);
            } else {
                freeSurface(instance, s.takeHandle());
            }
        }
        surfaces = keep;
    }

    private void findPopupParent(WFPopup popup) {
        if (popup.parent != null) return;

        for (WFToplevel t : toplevels) {
            if (t.getHandle() == popup.parentHandle) { popup.parent = t; return; }
        }
        for (WFPopup p : popups) {
            if (p.getHandle() == popup.parentHandle) { popup.parent = p; return; }
        }
    }

    // ── 主更新循环 ────────────────────────────────────────────────────────────

    public void update() {
        ProfilerFiller profiler = Minecraft.getInstance().getProfiler();
        profiler.push("winframe");

        profiler.push("native_update");
        update(instance);
        profiler.pop();

        // ── 同步顶层窗口列表 ──────────────────────────────────────────────────
        long[] toplevelHandles = toplevels(instance);
        deleteNonExistingToplevels(toplevelHandles);

        long[] popupHandles = popups(instance);
        deleteNonExistingPopups(popupHandles);

        // ── 状态请求 ──────────────────────────────────────────────────────────
        long[] minimizeReqs    = minimizeReq(instance);
        long[] maximizeReqs    = maximizeReq(instance);
        long[] unmaximizeReqs  = unmaximizeReq(instance);
        long[] fullscreenReqs  = fullscreenReq(instance);
        long[] unfullscreenReqs= unfullscreenReq(instance);
        long[] fullscreenedArr = fullscreened(instance);

        int[] moveReq   = moveRequest(instance);
        if (moveReq   != null) lastMoveRequestSerial = moveReq[0];

        int[] resizeReq = resizeRequest(instance);
        if (resizeReq != null) lastResizeRequest = new ResizeRequest(resizeReq[0], resizeReq[1]);

        // ── 重置 surface visited 标记 ─────────────────────────────────────────
        for (WFSurface s : surfaces) s.visited = false;

        profiler.push("surfaces");

        // ── 更新顶层窗口 ──────────────────────────────────────────────────────
        for (long handle : toplevelHandles) {
            WFToplevel toplevel = getOrCreateToplevel(handle);
            WFSurface root = toplevel.getSurfaceTree();
            toplevel.lastChild = updateSurfaceTree(root);

            updateGeometry(toplevel);
            toplevel.title = toplevelTitle(handle);
            toplevel.appID = toplevelAppID(handle);

            if (ArrayUtils.contains(minimizeReqs,    handle)) toplevel.requests.minimize    = true;
            if (ArrayUtils.contains(maximizeReqs,    handle)) toplevel.requests.maximize    = true;
            if (ArrayUtils.contains(unmaximizeReqs,  handle)) toplevel.requests.unmaximize  = true;
            if (ArrayUtils.contains(fullscreenReqs,  handle)) toplevel.requests.fullscreen  = true;
            if (ArrayUtils.contains(unfullscreenReqs,handle)) toplevel.requests.unfullscreen= true;

            toplevel.fullscreen = ArrayUtils.contains(fullscreenedArr, handle);
        }

        // ── 更新弹出窗口 ──────────────────────────────────────────────────────
        for (long handle : popupHandles) {
            WFPopup popup = getOrCreatePopup(handle);
            findPopupParent(popup);

            int[] offset = popupOffset(instance, handle);
            if (offset != null) { popup.offsetX = offset[0]; popup.offsetY = offset[1]; }

            WFSurface root = popup.getSurfaceTree();
            popup.lastChild = updateSurfaceTree(root);
            updateGeometry(popup);
        }

        // ── 清理未访问的 surface ──────────────────────────────────────────────
        deleteUnvisitedSurfaces();
        profiler.pop();

        // ── 解析 surface 父指针 ───────────────────────────────────────────────
        for (WFSurface s : surfaces) {
            s.parent = (s.parentHandle != 0) ? getOrCreateSurface(s.parentHandle) : null;
        }

        // ── 更新所有 surface 缓冲区 ───────────────────────────────────────────
        List<WFAbstractWindow> all = Stream.of(toplevels, popups)
                .flatMap(List::stream)
                .collect(Collectors.toList());

        // 截图限频：每 CAPTURE_INTERVAL 帧才真正截一次（方案1）
        captureFrameCounter++;
        boolean doCapture = (captureFrameCounter % CAPTURE_INTERVAL) == 0;

        for (WFAbstractWindow win : all) {
            // 可见性过滤：只截真正显示的窗口（方案2），其余跳过 PrintWindow
            boolean visible = WinFrame.instance != null && WinFrame.instance.isWindowVisible(win);
            for (WFSurface s = win.getSurfaceTree(); s != null; s = s.getNextChild()) {
                if (visible && doCapture) {
                    updateSurfaceData(instance, s);
                }
                calculateSubpos(s);  // 子坐标始终更新（廉价，不涉及截图）
            }
        }

        // ── 检测新 mapped 的窗口 ──────────────────────────────────────────────
        for (WFToplevel t : toplevels) {
            boolean mapped = t.isMapped();
            if (mapped && !t.wasMapped) newToplevels.add(t);
            t.wasMapped = mapped;
        }

        profiler.push("framebuffers");
        updateFramebuffers(all);
        profiler.pop();

        updateFocusOrder();

        // Windows 版：sendFrame 是空操作，但保留调用以兼容接口
        for (WFSurface s : surfaces) sendFrame(s.getHandle());

        profiler.pop();
    }

    // ── 渲染帧缓冲 ────────────────────────────────────────────────────────────

    private void updateFramebuffers(List<WFAbstractWindow> all) {
        for (WFAbstractWindow win : all) {
            if (win.framebuffer == null) {
                win.framebuffer = new WindowFramebuffer(win.getSurfaceTree());
                framebuffers.add(win.framebuffer);
            }
            // 只对可见窗口重绘离屏 FBO，不可见窗口跳过（与截图过滤一致）
            boolean visible = WinFrame.instance != null && WinFrame.instance.isWindowVisible(win);
            if (visible) win.framebuffer.render();
        }

        ArrayList<WindowFramebuffer> used = new ArrayList<>();
        for (WindowFramebuffer fb : framebuffers) {
            if (fb.surfaceTree.isAlive()) {
                used.add(fb);
            } else {
                fb.destroy();
            }
        }
        framebuffers.retainAll(used);
        WindowFramebuffer.endFrame();
    }

    // ── 几何更新 ──────────────────────────────────────────────────────────────

    private void updateGeometry(WFAbstractWindow win) {
        int[] data = surfaceXDGGeometry(win.surface.getHandle());
        win.geometry = (data == null)
                ? new SurfaceGeometry(0, 0, win.surface.width(), win.surface.height())
                : new SurfaceGeometry(data[0], data[1], data[2], data[3]);
    }

    private void calculateSubpos(WFSurface s) {
        if (s.parent != null) {
            calculateSubpos(s.parent);
            s.xSubpos = s.parent.xSubpos + s.xoff;
            s.ySubpos = s.parent.ySubpos + s.yoff;
        } else {
            s.xSubpos = s.ySubpos = 0;
        }
    }

    // ── 公开查询接口 ──────────────────────────────────────────────────────────

    public WFToplevel[] getToplevels()        { return toplevels.toArray(new WFToplevel[0]); }
    public WFToplevel[] getMappedToplevels()  { return toplevels.stream().filter(WFAbstractWindow::isMapped).toArray(WFToplevel[]::new); }
    public WFPopup[]    getPopups()           { return popups.toArray(new WFPopup[0]); }
    public WFPopup[]    getMappedPopups()     { return popups.stream().filter(WFAbstractWindow::isMapped).toArray(WFPopup[]::new); }

    public WFToplevel getToplevel(long handle) {
        return toplevels.stream().filter(t -> t.getHandle() == handle).findAny().orElse(null);
    }

    /** Windows 版始终返回空串（Java 层凭此识别 Windows 模式）。 */
    public String getSocket() { return socket(instance); }

    public boolean inputRegionContains(WFSurface surface, double x, double y) {
        return checkInputRegion(surface.getHandle(), x, y);
    }

    // ── 鼠标输入 ──────────────────────────────────────────────────────────────

    public void sendMotion(double x, double y)                     { pointerMotion(instance, x, y); }
    public void sendMotionRefocus(WFSurface surface, double x, double y) {
        pointerMotionFocus(instance, surface.getHandle(), x, y);
    }
    public void sendRelativeMotion(double dx, double dy)           { pointerRelMotion(instance, dx, dy); }
    public void sendMotionOutside()                                { pointerLeave(instance); }

    public boolean maybeLockPointer(WFSurface surface)            { return maybePointerLock(instance, surface.getHandle()); }
    public void    unlockPointer()                                 { pointerUnlock(instance); }

    public int  sendButton(int button, int state)                  { return pointerButton(instance, button, state); }
    public void sendScroll(int axis, double value)                 { pointerAxis(instance, axis, value); }

    public CursorShape getCursorShape() { return CursorShape.fromId(cursorShape(instance)); }

    // ── 键盘输入 ──────────────────────────────────────────────────────────────

    public void focusSurface(@Nullable WFToplevel toplevel) {
        long handle = (toplevel != null) ? toplevel.getHandle() : 0L;
        keyboardFocus(instance, handle);
        if (toplevel != null) {
            focusOrder.remove(toplevel);
            focusOrder.addLast(toplevel);
        }
    }

    public void activateKeyboard()   { keyboardActivate(instance); }
    public void deactivateKeyboard() { keyboardDeactivate(instance); }

    public void pressKey(int scancode)   { keyboardInput(instance, scancode, 1); }
    public void releaseKey(int scancode) { keyboardInput(instance, scancode, 0); }

    /** Windows 版无 xkb 内部状态，internalKeyUpdate 为空操作。 */
    public void internalKeyUpdate(int scancode, boolean pressed) {
        keyboardUpdate(instance, scancode, pressed);
    }

    // ── 焦点顺序 ──────────────────────────────────────────────────────────────

    private void updateFocusOrder() {
        focusOrder.removeIf(t -> !toplevels.contains(t));
        for (WFToplevel t : toplevels) {
            if (!focusOrder.contains(t)) focusOrder.addLast(t);
        }
    }

    public WFToplevel getMostRecentFocus() {
        updateFocusOrder();
        return focusOrder.peekLast();
    }

    public Stream<WFToplevel> getMostToLeastRecentFocus() {
        updateFocusOrder();
        LinkedList<WFToplevel> reversed = new LinkedList<>(focusOrder);
        Collections.reverse(reversed);
        return reversed.stream();
    }

    // ── 窗口大小 / 状态控制 ───────────────────────────────────────────────────

    public void resizeToplevelInteractive(WFToplevel toplevel, int w, int h) { toplevelResize(toplevel.getHandle(), w, h, true); }
    public void resizeToplevel(WFToplevel toplevel, int w, int h)            { toplevelResize(toplevel.getHandle(), w, h, false); }
    public void resizeToplevelOverride(WFToplevel toplevel, int w, int h)   { toplevelResizeOvr(toplevel.getHandle(), w, h); }
    public void maximizeToplevel(WFToplevel toplevel)                        { toplevelMaximize(instance, toplevel.getHandle()); }
    public void fullscreenToplevel(WFToplevel toplevel)                      { toplevelFullscreen(instance, toplevel.getHandle()); }
    public void unfullscreenToplevel(WFToplevel toplevel)                    { toplevelUnfullscreen(instance, toplevel.getHandle()); }
    public void minimizeToplevel(WFToplevel toplevel)                        { toplevelMinimize(instance, toplevel.getHandle()); }
    public void unmaximizeToplevel(WFToplevel toplevel)                      { toplevelUnmaximize(instance, toplevel.getHandle()); }
    public void closeToplevel(WFToplevel toplevel)                           { toplevelClose(instance, toplevel.getHandle()); }
    public void activateToplevel(WFToplevel toplevel)                        { toplevelActivate(instance, toplevel.getHandle()); }

    // ── 请求队列 ──────────────────────────────────────────────────────────────

    @Nullable public Integer checkMoveRequest() {
        if (lastMoveRequestSerial == null) return null;
        int s = lastMoveRequestSerial;
        lastMoveRequestSerial = null;
        return s;
    }

    @Nullable public ResizeRequest checkResizeRequest() {
        if (lastResizeRequest == null) return null;
        ResizeRequest r = lastResizeRequest;
        lastResizeRequest = null;
        return r;
    }

    // ── 输出尺寸 ──────────────────────────────────────────────────────────────

    public void resizeOutput(int w, int h)      { outputResize(instance, w, h); }
    public void setOutputBounds(int w, int h)   { outputSetBounds(instance, w, h); }
    public Size getOutputSize()   { int[] s = outputSize(instance);   return new Size(s[0], s[1]); }
    public Size getOutputBounds() { int[] s = outputBounds(instance); return new Size(s[0], s[1]); }

    // ── 桌面入口 / 应用启动 ───────────────────────────────────────────────────

    public RawDesktopEntry   loadDesktopEntry(File path)   { return loadDesktopEntry(instance, path.getAbsolutePath()); }
    public RawDesktopEntry[] loadSystemDesktopEntries()    { return loadDesktopEntries(instance); }
    public boolean execApp(String appId)                   { return execApp(instance, appId); }

    // ── 键盘映射（Windows 版 stub）────────────────────────────────────────────

    public void   setKeymapDefault()              { setKeymapDefault(instance); }
    public String exportKeymap()                  { return exportKeymap(instance); }
    public boolean setKeymapFromStr(String km)    { return setKeymapFromStr(instance, km); }

    // ── DnD（暂未实现）───────────────────────────────────────────────────────

    @Nullable public Integer checkDndRequest() {
        int[] r = checkDndRequest(instance);
        return r == null ? null : r[0];
    }
    public void dndCancel()                                                  { dndCancel(instance); }
    public void dndDrop()                                                    { dndDrop(instance); }
    public void sendDndMotion(WFSurface surface, double x, double y)         { dndMotion(instance, surface == null ? 0 : surface.getHandle(), x, y); }

    // ── SVG 渲染（Windows 版暂未实现，始终返回 false）────────────────────────

    public boolean renderSVG(File file, int w, int h, long ptr)             { return renderSVG(file.getAbsolutePath(), w, h, ptr); }

    // ── 销毁 ──────────────────────────────────────────────────────────────────

    public void shutdown() { destroy(instance); }

    // =========================================================================
    // JNI 原生方法声明（与 C 层 bridge.cpp 一一对应）
    // =========================================================================

    private static native long   init(long glfwGetProcAddress, long eglDisplay);
    private static native void   setHookDllPath(String path);
    private static native void   update(long inst);
    private static native String socket(long inst);
    private static native void   sendFrame(long handle);

    private static native void   updateSurfaceData(long inst, WFSurface surface);

    private static native long[] toplevels(long inst);
    private static native long   toplevelSurface(long inst, long handle);
    private static native String toplevelTitle(long handle);
    private static native String toplevelAppID(long handle);

    private static native void   toplevelResize(long handle, int w, int h, boolean interactive);
    private static native void   toplevelResizeOvr(long handle, int w, int h);
    private static native void   toplevelMaximize(long inst, long handle);
    private static native void   toplevelFullscreen(long inst, long handle);
    private static native void   toplevelUnfullscreen(long inst, long handle);
    private static native void   toplevelMinimize(long inst, long handle);
    private static native void   toplevelUnmaximize(long inst, long handle);
    private static native void   toplevelClose(long inst, long handle);
    private static native void   toplevelActivate(long inst, long handle);

    private static native long[] minimizeReq(long inst);
    private static native long[] maximizeReq(long inst);
    private static native long[] unmaximizeReq(long inst);
    private static native long[] fullscreenReq(long inst);
    private static native long[] unfullscreenReq(long inst);
    private static native int[]  moveRequest(long inst);
    private static native int[]  resizeRequest(long inst);
    private static native long[] fullscreened(long inst);

    private static native long[] popups(long inst);
    private static native long   popupSurface(long inst, long handle);
    private static native long   popupParent(long inst, long handle);
    private static native int[]  popupOffset(long inst, long handle);

    private static native int[]  surfaceXDGGeometry(long handle);
    private static native int[]  surfaceSize(long inst, long handle);

    private        native WFSurface updateSurfaceTree(WFSurface root);

    private static native boolean checkInputRegion(long surfHandle, double x, double y);

    private static native void    pointerMotion(long inst, double x, double y);
    private static native void    pointerMotionFocus(long inst, long handle, double x, double y);
    private static native void    pointerRelMotion(long inst, double dx, double dy);
    private static native boolean maybePointerLock(long inst, long handle);
    private static native void    pointerUnlock(long inst);
    private static native void    pointerLeave(long inst);
    private static native int     pointerButton(long inst, int button, int state);
    private static native void    pointerAxis(long inst, int axis, double value);
    private static native int     cursorShape(long inst);

    private static native void    keyboardFocus(long inst, long surfHandle);
    private static native void    keyboardActivate(long inst);
    private static native void    keyboardDeactivate(long inst);
    private static native void    keyboardInput(long inst, int scancode, int action);
    private static native void    keyboardUpdate(long inst, int scancode, boolean pressed);

    private static native void inj_shutdown_all();

    private static native int[]   outputSize(long inst);
    private static native int[]   outputBounds(long inst);
    private static native void    outputResize(long inst, int w, int h);
    private static native void    outputSetBounds(long inst, int w, int h);

    private static native void    freeSurface(long inst, long handle);
    private static native void    freeToplevel(long inst, long handle);
    private static native void    freePopup(long inst, long handle);
    private static native void    deleteDmabuf(long inst, long handle);

    private static native RawDesktopEntry   loadDesktopEntry(long inst, String path);
    private static native RawDesktopEntry[] loadDesktopEntries(long inst);
    private static native boolean           renderSVG(String path, int w, int h, long ptr);
    private static native boolean           execApp(long inst, String appId);

    private static native void    setKeymapDefault(long inst);
    private static native String  exportKeymap(long inst);
    private static native boolean setKeymapFromStr(long inst, String km);

    private static native int[]   checkDndRequest(long inst);
    private static native boolean checkDndActive(long inst);
    private static native void    dndCancel(long inst);
    private static native void    dndDrop(long inst);
    private static native void    dndMotion(long inst, long surface, double x, double y);
    private static native long    dndIcon(long inst);

    private static native void    destroy(long inst);

    // ── 值类型 ───────────────────────────────────────────────────────────────

    public static record Size(int width, int height) {}
    public static record ResizeRequest(int serial, int edges) {}
}
