package com.wzz.winframe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.stream.Stream;

import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.blaze3d.platform.InputConstants;
import com.wzz.winframe.WindowDisplay.DisplayHitResult;
import com.wzz.winframe.bridge.WFAbstractWindow;
import com.wzz.winframe.bridge.WFAbstractWindow.SurfaceGeometry;
import com.wzz.winframe.bridge.WFPopup;
import com.wzz.winframe.bridge.WFSurface;
import com.wzz.winframe.bridge.WFToplevel;
import com.wzz.winframe.bridge.WinFrameBridge;
import com.wzz.winframe.bridge.WinFrameBridge.ResizeRequest;
import com.wzz.winframe.bridge.WinFrameBridge.Size;
import com.wzz.winframe.desktop.WinDesktopManager;
import com.wzz.winframe.grabs.MoveGrab;
import com.wzz.winframe.grabs.PointerGrabMap;
import com.wzz.winframe.grabs.PointerGrabMap.ImplicitGrab;
import com.wzz.winframe.grabs.ResizeGrab;
import com.wzz.winframe.gui.AppLauncherScreen;
import com.wzz.winframe.gui.WinFrameHudRenderer;
import com.wzz.winframe.gui.WindowManagerScreen;
import com.wzz.winframe.item.WindowItem;
import com.wzz.winframe.item.WindowItemManager;
import com.wzz.winframe.render.WindowInHandRenderer;
import com.wzz.winframe.render.WindowInItemFrameRenderer;
import com.wzz.winframe.settings.WinFrameSettings;
import com.wzz.winframe.settings.WinFrameSettingsManager;
import com.wzz.winframe.render.model.WindowItemModel;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * WinFrame Mod 主类（Forge 1.20.1，Windows 专用）。
 *
 * 将 Win32 桌面应用窗口以 3D 画框的形式嵌入 Minecraft 世界，
 * 支持完整的鼠标 / 键盘交互。
 */
@Mod(WinFrame.MOD_ID)
public class WinFrame {

    public static final String MOD_ID = "winframe";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** 全局单例 */
    public static WinFrame instance;

    // ── 子系统 ────────────────────────────────────────────────────────────────

    public WinFrameSettingsManager settingsManager;
    public WinFrameSettings        settings;

    public WinFrameBridge  bridge = null;
    /** Windows 版始终为空串，仅用于兼容性日志。 */
    public String          nativeId = "";

    public ArrayList<WindowDisplay> displays = new ArrayList<>();

    public boolean    overridePickBlock = false;
    public HitResult  trueGameHitResult = null;

    public WFToplevel pinnedToplevel = null;

    public WindowItemManager   itemManager;
    public WinDesktopManager   desktopManager;

    public KeyMapping keyOpenScreen;
    public KeyMapping keyOpenAppLauncher;
    public KeyMapping keyCaptureKeyboard;

    public WindowInHandRenderer       windowInHandRenderer    = new WindowInHandRenderer();
    public WindowInItemFrameRenderer  windowInItemFrameRenderer = new WindowInItemFrameRenderer();
    public WinFrameHudRenderer        hudRenderer;

    public PointerGrabMap pointerGrabs;

    public DisplayHitResult hoveredDisplay = null;

    public KeyboardCaptureMode keyboardCaptureMode = KeyboardCaptureMode.NONE;
    public PointerCapture      pointerCapture = null;

    // 拖拽转视角：键盘模式下按住鼠标键期间临时锁定光标(相对模式)，
    // 把帧间相对移动转发给游戏(转视角)，松开恢复自由光标。-1 表示未拖拽。
    private int draggingButton = -1;

    private boolean playerUsingWindowItem     = false;
    private boolean playerWasUsingWindowItem  = false;

    @Nullable
    public CursorShape cursorShape = null;

    // ── 构造 ──────────────────────────────────────────────────────────────────
    @SuppressWarnings("removal")
    public WinFrame() {
        instance = this;

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        // 注册物品（DeferredRegister 在 WindowItem 内部初始化）
        WindowItem.register(modBus);

        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> this::clientSetup);
        modBus.addListener(this::onClientSetup);
        modBus.addListener(this::onRegisterShaders);
        modBus.addListener(this::onRegisterKeyMappings);
    }

    // ── Mod 生命周期 ──────────────────────────────────────────────────────────

    private void clientSetup() {
        LOGGER.info("[WinFrame] Client side initializing");
        instance = this;
    }

    private void onRegisterShaders(net.minecraftforge.client.event.RegisterShadersEvent event) {
        try {
            event.registerShader(
                new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(),
                    com.wzz.winframe.render.WindowRenderTypes.SH_CUTOUT,
                    com.wzz.winframe.render.WindowRenderTypes.WINDOW_FORMAT),
                si -> com.wzz.winframe.render.WindowRenderTypes.CUTOUT_SHADER = si);
            event.registerShader(
                new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(),
                    com.wzz.winframe.render.WindowRenderTypes.SH_TRANSLUCENT,
                    com.wzz.winframe.render.WindowRenderTypes.WINDOW_FORMAT),
                si -> com.wzz.winframe.render.WindowRenderTypes.TRANSLUCENT_SHADER = si);
            event.registerShader(
                new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(),
                    com.wzz.winframe.render.WindowRenderTypes.SH_CUTOUT_RGSS,
                    com.wzz.winframe.render.WindowRenderTypes.WINDOW_FORMAT),
                si -> com.wzz.winframe.render.WindowRenderTypes.CUTOUT_RGSS_SHADER = si);
            event.registerShader(
                new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(),
                    com.wzz.winframe.render.WindowRenderTypes.SH_TRANSLUCENT_RGSS,
                    com.wzz.winframe.render.WindowRenderTypes.WINDOW_FORMAT),
                si -> com.wzz.winframe.render.WindowRenderTypes.TRANSLUCENT_RGSS_SHADER = si);
        } catch (java.io.IOException e) {
            LOGGER.error("[WinFrame] Failed to register window shaders", e);
        }
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            WindowItemModel.register();
            pointerGrabs = new PointerGrabMap(this);
            hudRenderer  = new WinFrameHudRenderer(this);
            itemManager  = new WindowItemManager(this);
            hudRenderer.register();

            // 注册游戏世界渲染事件
            MinecraftForge.EVENT_BUS.addListener(this::onRenderLevelStage);
            MinecraftForge.EVENT_BUS.addListener(this::onClientTick);
            MinecraftForge.EVENT_BUS.register(this);
        });
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        keyOpenScreen      = new KeyMapping("key.winframe.windowManager",  InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.winframe");
        keyOpenAppLauncher = new KeyMapping("key.winframe.appLauncher",    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.winframe");
        keyCaptureKeyboard = new KeyMapping("key.winframe.captureKeyboard",InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.winframe");

        event.register(keyOpenScreen);
        event.register(keyOpenAppLauncher);
        event.register(keyCaptureKeyboard);
    }

    // ── 每帧更新 ─────────────────────────────────────────────────────────────

    /**
     * 主更新入口，对应原版 WaylandCraft.update()。
     * 由 MinecraftMixin 在每帧结束时调用。
     */
    public void update() {
        if (bridge == null) {
            bridge         = WinFrameBridge.start();
            nativeId       = bridge.getSocket(); // Windows 版返回 ""
            desktopManager = new WinDesktopManager(this);
            settingsManager= new WinFrameSettingsManager(this);
            settings       = settingsManager.load();

            LOGGER.info("[WinFrame] Bridge started (Windows mode, nativeId='{}')", nativeId);
        }
        bridge.update();
    }

    // ── 世界渲染 ─────────────────────────────────────────────────────────────

    private void onRenderLevelStage(RenderLevelStageEvent event) {
        if (bridge == null) return;
        // AFTER_TRANSLUCENT_BLOCKS 阶段渲染窗口画框
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            displays.forEach(d -> d.render(event));
        }
        // AFTER_ENTITIES 阶段更新世界状态
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            updateWorld(event);
        }
    }

    private void updateWorld(RenderLevelStageEvent event) {
        // 弹出窗口与顶层窗口同步
        for (WFPopup popup : bridge.getMappedPopups()) {
            WFAbstractWindow root = popup;
            while (root instanceof WFPopup p && p.getParent() instanceof WFPopup) root = p.getParent();
            WFToplevel toplevel = (root instanceof WFToplevel t) ? t : null;
            if (toplevel == null) continue;

            boolean tlHasWindow  = hasDisplayFor(toplevel);
            boolean popHasWindow = hasDisplayFor(popup);
            if (tlHasWindow && !popHasWindow)  getOrCreateDisplay(popup);
            else if (!tlHasWindow && popHasWindow) displays.removeIf(w -> w.window == popup);
        }

        displays.removeIf(d -> !d.isValid());
        displays.forEach(WindowDisplay::updateGeometry);

        for (WFPopup popup : bridge.getMappedPopups()) anchorToParent(popup);

        updateDisplayRequests();

        itemManager.giveItemsIfMissing(bridge.getNewToplevels());

        boolean inWMScreen = Minecraft.getInstance().screen instanceof WindowManagerScreen;

        if (!inWMScreen) {
            WFToplevel focus = bridge.getMostToLeastRecentFocus()
                    .filter(this::hasDisplayFor)
                    .findFirst()
                    .orElse(null);
            bridge.focusSurface(focus);
        }

        // 持物品时锚定窗口到玩家视角
        if (Minecraft.getInstance().player == null || !Minecraft.getInstance().player.isUsingItem())
            playerUsingWindowItem = false;

        if (playerUsingWindowItem) {
            ItemStack item = Minecraft.getInstance().player.getUseItem();
            if (item.is(WindowItem.WINDOW.get())) {
                WFToplevel toplevel = WindowItem.getToplevel(item);
                if (toplevel != null) {
                    WindowDisplay display = getOrCreateDisplay(toplevel);
                    if (!playerWasUsingWindowItem) display.anchorDistance = 2.0;
                    display.anchorToCamera(Minecraft.getInstance().gameRenderer.getMainCamera());
                    bridge.focusSurface(toplevel);
                }
            } else {
                playerUsingWindowItem = false;
            }
        }
        playerWasUsingWindowItem = playerUsingWindowItem;

        updateOutputSize(inWMScreen);
        processPointerMotion(Minecraft.getInstance().gameRenderer.getMainCamera());
    }

    public void startUsingWindowItem() { playerUsingWindowItem = true; }

    // ── 键盘捕获 ─────────────────────────────────────────────────────────────

    public void enableKeyboardCapture(boolean hardCapture) {
        if (keyboardCaptureMode != KeyboardCaptureMode.NONE) return;
        keyboardCaptureMode = hardCapture ? KeyboardCaptureMode.HARD_CAPTURE : KeyboardCaptureMode.CAPTURE;
        bridge.activateKeyboard();

        // 键盘模式 = 把鼠标完全交给游戏：解除 MC 的光标锁定，变回自由的 Windows 原生光标。
        // 这样 MC 不再把鼠标当视角控制器（不再锁中心/产生 turnPlayer），
        // 鼠标移动和点击直接转发给目标窗口，游戏自己处理（点 UI / 右键转视角 / Alt 释放）。
        long win = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(win, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        // 光标放到窗口中心，作为起点
        int[] ww = new int[1], wh = new int[1];
        GLFW.glfwGetWindowSize(win, ww, wh);
        GLFW.glfwSetCursorPos(win, ww[0] / 2.0, wh[0] / 2.0);

        // 关键修复：键盘要发给一个目标窗口（native 的 focusedWindow）。
        // 此前 focusedWindow 仅在准星悬停时设置，按 G 时常为 null → 键盘从未生效。
        // 这里主动确定目标：优先准星悬停的窗口，否则 pin 的，否则最近聚焦的。
        WFToplevel target = null;
        if (hoveredDisplay != null && hoveredDisplay.target != null
                && hoveredDisplay.target.window instanceof WFToplevel t) {
            target = t;
        }
        if (target == null) target = pinnedToplevel;
        if (target == null) target = bridge.getMostRecentFocus();
        if (target != null) bridge.focusSurface(target);
    }

    public void disableKeyboardCapture() {
        if (keyboardCaptureMode == KeyboardCaptureMode.NONE) return;
        keyboardCaptureMode = KeyboardCaptureMode.NONE;
        bridge.deactivateKeyboard();
        disablePointerCapture();

        // 若退出时仍在拖拽，先释放抓取的键并清拖拽状态，避免状态残留。
        if (draggingButton != -1) {
            pointerGrabs.releaseAll();
            draggingButton = -1;
        }

        // 恢复 MC 的游戏光标锁定（相对模式），把鼠标控制权还给 MC。
        long win = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(win, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
    }

    // ── 客户端 Tick ──────────────────────────────────────────────────────────

    private void onClientTick(ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (Minecraft.getInstance().player == null)  return;

        if (keyOpenScreen.consumeClick()) {
            keyboardCaptureMode = KeyboardCaptureMode.NONE;
            pointerGrabs.releaseAll();
            Minecraft.getInstance().setScreen(new WindowManagerScreen(this));
            return;
        }
        if (keyOpenAppLauncher.consumeClick()) {
            Minecraft.getInstance().setScreen(new AppLauncherScreen(this));
            return;
        }
        if (keyCaptureKeyboard.consumeClick()) {
            enableKeyboardCapture(false);
        }
    }

    // ── 加入世界 ─────────────────────────────────────────────────────────────

    @SubscribeEvent
    public void onClientJoin(EntityJoinLevelEvent event) {
        Minecraft mc = Minecraft.getInstance();
        // 只在“玩家自己”加入世界时触发，否则每个实体生成都会刷屏并触发昂贵操作
        if (event.getEntity() != mc.player) return;

        mc.getChatListener().handleSystemMessage(
                Component.literal("[WinFrame] Windows compositor active"), false);
        if (bridge != null) itemManager.giveItemsIfMissing(bridge.getMappedToplevels());
    }

    // ── 显示请求处理 ─────────────────────────────────────────────────────────

    private void updateDisplayRequests() {
        // 最小化 → 隐藏画框
        displays.removeIf(w -> w.window instanceof WFToplevel t && t.requests.minimize);
        Stream.of(bridge.getToplevels()).forEach(t -> t.requests.minimize = false);

        // 最大化 / 取消最大化
        for (WFToplevel t : bridge.getMappedToplevels()) {
            if (t.requests.maximize && t.requests.unmaximize) {
                t.restoreGeometry = null;
            } else if (t.requests.maximize) {
                t.restoreGeometry = t.geometry;
                bridge.maximizeToplevel(t);
            } else if (t.requests.unmaximize) {
                SurfaceGeometry geo = t.restoreGeometry != null ? t.restoreGeometry : t.geometry;
                bridge.resizeToplevel(t, geo.width(), geo.height());
                t.restoreGeometry = null;
            }
            t.requests.maximize = t.requests.unmaximize = false;
        }

        // 全屏 / 退出全屏
        for (WFToplevel t : bridge.getToplevels()) {
            if (t.requests.fullscreen && t.requests.unfullscreen) {
                t.restoreGeometry = null;
            } else if (t.requests.fullscreen) {
                t.restoreGeometry = t.geometry;
                bridge.fullscreenToplevel(t);
            } else if (t.requests.unfullscreen) {
                SurfaceGeometry geo = t.restoreGeometry != null ? t.restoreGeometry : t.geometry;
                bridge.unfullscreenToplevel(t);
                bridge.resizeToplevel(t, geo.width(), geo.height());
                t.restoreGeometry = null;
            }
            t.requests.fullscreen = t.requests.unfullscreen = false;
        }

        // 移动请求
        Integer moveSerial = bridge.checkMoveRequest();
        if (moveSerial != null) {
            ImplicitGrab implicit = pointerGrabs.dropImplicitMatching(moveSerial);
            if (implicit != null) pointerGrabs.startExclusive(new MoveGrab(implicit));
        }

        // 缩放请求
        ResizeRequest resizeReq = bridge.checkResizeRequest();
        if (resizeReq != null) {
            ImplicitGrab implicit = pointerGrabs.dropImplicitMatching(resizeReq.serial());
            if (implicit != null) pointerGrabs.startExclusive(new ResizeGrab(implicit, resizeReq.edges()));
        }

        // DnD（暂不实现，取消所有请求）
        Integer dndSerial = bridge.checkDndRequest();
        if (dndSerial != null) {
            LOGGER.debug("[WinFrame] DnD not implemented on Windows, cancelling");
            bridge.dndCancel();
        }
    }

    // ── 输出尺寸同步 ─────────────────────────────────────────────────────────

    private void updateOutputSize(boolean inWMScreen) {
        int w = Minecraft.getInstance().getWindow().getWidth();
        int h = Minecraft.getInstance().getWindow().getHeight();
        Size size = bridge.getOutputSize();
        if (size.width() != w || size.height() != h) {
            bridge.resizeOutput(w, h);
            if (!inWMScreen) bridge.setOutputBounds(w, h);
        }
    }

    // ── 鼠标处理 ─────────────────────────────────────────────────────────────

    private void processPointerMotion(net.minecraft.client.Camera camera) {
        this.cursorShape = null;

        this.hoveredDisplay     = null;
        this.overridePickBlock  = false;

        if (Minecraft.getInstance().screen instanceof WindowManagerScreen) return;
        if (Minecraft.getInstance().screen != null) {
            pointerGrabs.releaseAll();
            bridge.sendMotionOutside();
            return;
        }

        Vec3 pos  = camera.getPosition();
        // 键盘模式（自由光标）：用屏幕光标位置发射线，让鼠标能自由指向窗口里的 UI。
        // 非键盘模式：沿用屏幕中心准星（相机视线）。
        Vec3 look;
        if (keyboardCaptureMode != KeyboardCaptureMode.NONE) {
            look = cursorWorldRay(camera);
        } else {
            look = new Vec3(camera.getLookVector());
        }

        DisplayHitResult best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        for (WindowDisplay d : displays) {
            DisplayHitResult hit = d.intersect(pos, look);
            if (hit == null || hit.isMiss()) continue;
            double dist = hit.position.distanceToSqr(pos);
            if (best == null || dist < bestDist) { best = hit; bestDist = dist; }
        }

        // 检查游戏自身 hit result 是否更近
        HitResult gameHit = trueGameHitResult;
        double gameDist   = (gameHit == null || gameHit.getType() == HitResult.Type.MISS)
                ? Double.POSITIVE_INFINITY : gameHit.getLocation().distanceToSqr(pos);
        if (gameDist < bestDist) best = null;

        if (best != null && Minecraft.getInstance().player != null &&
                !best.position.closerThan(pos, Minecraft.getInstance().player.getBlockReach()))
            best = null;

        if (!pointerGrabs.isExclusiveGrabActive()) hoveredDisplay = best;

        if (pointerGrabs.isGrabActive()) {
            this.overridePickBlock = true;
            this.cursorShape = bridge.getCursorShape();
            pointerGrabs.moveWorld(pos, look, new Vec3(camera.getUpVector()));
            if (best != null) pointerGrabs.hover(best.target.window, best.surface, best.surfaceLocalRelative.x, best.surfaceLocalRelative.y);
            else              pointerGrabs.hoverNone();
            return;
        }

        if (hoveredDisplay != null && !canStartInteracting()) hoveredDisplay = null;
        if (hoveredDisplay != null) overridePickBlock = true;

        if (hoveredDisplay != null && hoveredDisplay.dist >= 0) {
            WFSurface surface = hoveredDisplay.surface;
            Vec3 rel = hoveredDisplay.surfaceLocalRelative;

            this.cursorShape = bridge.getCursorShape();
            // 自由光标模式：只发送绝对位置（refocus），不再创建 pointerCapture 相对锁定。
            bridge.sendMotionRefocus(surface, rel.x, rel.y);
        } else {
            bridge.sendMotionOutside();
        }
    }

    /**
     * 把当前屏幕光标位置反投影成一条世界射线方向（单位向量）。
     * 思路：以相机基向量(look/up/left)为基础，按光标相对屏幕中心的归一化偏移、
     * 用垂直 FOV 缩放，合成出指向光标的视线方向。
     */
    private Vec3 cursorWorldRay(net.minecraft.client.Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        double cx = mc.mouseHandler.xpos();
        double cy = mc.mouseHandler.ypos();
        // 关键：必须用与 xpos/ypos 完全同尺度的窗口尺寸。
        // xpos/ypos 来自 GLFW（glfwGetCursorPos），所以这里也用 glfwGetWindowSize，
        // 而不是 getWidth()（帧缓冲物理像素）——后者在高 DPI / Windows 缩放下与 xpos
        // 尺度不同，会让 ndc 只覆盖一小段，表现为"只有小部分窗口区域能命中/转向"。
        long winH = mc.getWindow().getWindow();
        int[] ww = new int[1], wh = new int[1];
        org.lwjgl.glfw.GLFW.glfwGetWindowSize(winH, ww, wh);
        int w = ww[0], h = wh[0];
        if (w <= 0 || h <= 0) return new Vec3(camera.getLookVector());

        // 归一化到 [-1, 1]，屏幕中心为 0；x 向右为正，y 向上为正
        double ndcX = (cx / w) * 2.0 - 1.0;
        double ndcY = 1.0 - (cy / h) * 2.0;

        // 垂直 FOV（弧度）。用 public 的基础 FOV 设置值。
        // 注意：这不含动态 FOV（疾跑/药水）等运行时调整，可能与实际渲染略有偏差，
        // 影响的是命中点精度，不影响"能否命中"。如需更准可后续接入实际渲染 FOV。
        double fovDeg = mc.options.fov().get();
        double fovRad = Math.toRadians(fovDeg);
        double aspect = (double) w / (double) h;
        double tanHalf = Math.tan(fovRad / 2.0);

        // 相机基向量
        Vec3 look = new Vec3(camera.getLookVector()).normalize();
        Vec3 up   = new Vec3(camera.getUpVector()).normalize();
        // 左向量 = up × look（右手系），屏幕右方向为 -left
        Vec3 left = up.cross(look).normalize();
        Vec3 right = left.scale(-1.0);

        // 合成：look 前进，右/上按 ndc * tan(fov/2) 偏移（x 额外乘宽高比）
        Vec3 dir = look
                .add(right.scale(ndcX * tanHalf * aspect))
                .add(up.scale(ndcY * tanHalf));
        return dir.normalize();
    }

    public boolean onButtonPress(long windowHandle, int button, int action, int modifiers) {
        if (action == 0 && pointerGrabs.isGrabActive(button)) {
            pointerGrabs.release(button);
            // 松开拖拽键：恢复自由光标
            if (draggingButton == button) endDragTurn();
            return true;
        }
        if (pointerGrabs.isExclusiveGrabActive()) return true;

        if (action == 1) {
            if (!pointerGrabs.isImplicitActive() && hoveredDisplay != null && hoveredDisplay.dist >= 0) {
                pointerGrabs.startImplicit(hoveredDisplay);
                WFAbstractWindow win = hoveredDisplay.target.window;
                if (win instanceof WFToplevel t) bridge.focusSurface(t);
                // 键盘模式下按住命中窗口的键：进入拖拽转视角（锁定光标相对模式）。
                // 游戏自己根据 按下→是否移动→松开 判断这是点击还是拖拽转视角。
                if (keyboardCaptureMode != KeyboardCaptureMode.NONE && draggingButton == -1) {
                    beginDragTurn(button);
                }
            }
            if (pointerGrabs.isImplicitActive()) { pointerGrabs.sendImplicitButton(button); return true; }
            if (hoveredDisplay != null) return true;
        }
        return false;
    }

    /** 进入拖拽转视角：锁定光标为相对模式，MC 的 turnPlayer 会产生相对 dx/dy 供转发。 */
    private void beginDragTurn(int button) {
        draggingButton = button;
        long win = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(win, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
    }

    /** 退出拖拽转视角：恢复自由光标，光标回到屏幕中心。 */
    private void endDragTurn() {
        draggingButton = -1;
        long win = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(win, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        int[] ww = new int[1], wh = new int[1];
        GLFW.glfwGetWindowSize(win, ww, wh);
        GLFW.glfwSetCursorPos(win, ww[0] / 2.0, wh[0] / 2.0);
    }

    public boolean onMouseTurn(double dx, double dy) {
        // 拖拽转视角中：把 MC 锁定模式下产生的帧间相对位移转发给游戏（游戏读 delta 转镜头）。
        if (draggingButton != -1) {
            bridge.sendRelativeMotion(dx, dy);
            return true;
        }
        return false;
    }

    public boolean onScroll(long windowHandle, double scrollX, double scrollY) {
        if (playerUsingWindowItem) {
            WFToplevel toplevel = WindowItem.getToplevel(Minecraft.getInstance().player.getUseItem());
            if (toplevel != null) {
                WindowDisplay display = getDisplay(toplevel);
                if (display != null) { display.adjustAnchorDistance(scrollY); return true; }
            }
        }
        if (pointerGrabs.isExclusiveGrabActive()) { pointerGrabs.onScroll(scrollX, scrollY); return true; }
        if (hoveredDisplay != null) {
            if (hoveredDisplay.dist < 0) return true;
            // Windows SendInput 滚轮与 Wayland axis 方向相同，不需要额外取反
            bridge.sendScroll(0, -scrollY * 10);
            bridge.sendScroll(1, -scrollX * 10);
            WFAbstractWindow win = hoveredDisplay.target.window;
            if (win instanceof WFToplevel t) bridge.focusSurface(t);
            return true;
        }
        return false;
    }

    public boolean onKeyPress(long windowHandle, int key, int scancode, int action, int modifiers) {
        // Alt+Q 切换键盘捕获
        if (key == GLFW.GLFW_KEY_Q && modifiers == GLFW.GLFW_MOD_ALT) {
            if (action == 0) return true;
            if (keyboardCaptureMode != KeyboardCaptureMode.HARD_CAPTURE) enableKeyboardCapture(true);
            else disableKeyboardCapture();
            return true;
        }

        if (keyboardCaptureMode == KeyboardCaptureMode.NONE) return false;

        if (keyboardCaptureMode == KeyboardCaptureMode.CAPTURE && key == GLFW.GLFW_KEY_ESCAPE) {
            disableKeyboardCapture();
            return true;
        }

        // Windows 版不需要 +8 偏移（只有 Wayland 平台的 GLFW 需要）
        if (action == GLFW.GLFW_PRESS)   bridge.pressKey(scancode);
        else if (action == GLFW.GLFW_RELEASE) bridge.releaseKey(scancode);

        return true;
    }

    /**
     * Windows 版 scancode 修正：不做任何偏移。
     * 原版对 Wayland 平台需要 +8，Windows 平台直接使用 GLFW scancode。
     */
    public static int correctScancode(int scancode) {
        return scancode;  // Windows: no offset needed
    }

    // ── 显示管理 ─────────────────────────────────────────────────────────────

    @Nullable public WindowDisplay getDisplay(WFAbstractWindow window) {
        return displays.stream().filter(d -> d.window == window).findAny().orElse(null);
    }

    public WindowDisplay getOrCreateDisplay(WFAbstractWindow window) {
        WindowDisplay d = getDisplay(window);
        if (d != null) return d;
        d = new WindowDisplay(window);
        displays.add(d);
        return d;
    }

    public boolean hasDisplayFor(WFAbstractWindow window) { return getDisplay(window) != null; }

    /**
     * 判断窗口是否“真正可见”，用于决定是否每帧截图（性能优化）。
     * 可见条件：在世界中固定显示 / 被 pin / 当前打开了会显示窗口的界面（WM/启动器）。
     * 不可见的窗口跳过截图，避免对所有系统窗口做昂贵的 PrintWindow。
     */
    public boolean isWindowVisible(WFAbstractWindow window) {
        if (window == null) return false;
        // 打开窗口管理器/启动器时，需要看到所有窗口
        net.minecraft.client.gui.screens.Screen sc = Minecraft.getInstance().screen;
        if (sc instanceof WindowManagerScreen || sc instanceof AppLauncherScreen) return true;
        // 世界中固定显示
        if (hasDisplayFor(window)) return true;
        // 被 pin 到 HUD
        if (window == pinnedToplevel) return true;
        // 手持窗口物品（主手/副手）
        net.minecraft.client.player.LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && window instanceof WFToplevel t) {
            if (WindowItem.getToplevel(p.getMainHandItem()) == t) return true;
            if (WindowItem.getToplevel(p.getOffhandItem()) == t) return true;
        }
        return false;
    }

    // ── 指针捕获 ─────────────────────────────────────────────────────────────

    public void disablePointerCapture() {
        if (pointerCapture == null) return;
        bridge.unlockPointer();
        pointerCapture = null;
    }

    // ── 弹出窗口锚定 ─────────────────────────────────────────────────────────

    private void anchorToParent(WFPopup popup) {
        WindowDisplay window = getDisplay(popup);
        WindowDisplay parent = getDisplay(popup.getParent());
        if (window == null || parent == null) return;

        if (parent.window instanceof WFPopup p) anchorToParent(p);

        window.rotate(parent.normal(), parent.down());

        int x = popup.offsetX - popup.geometry.x() + parent.window.geometry.x();
        int y = popup.offsetY - popup.geometry.y() + parent.window.geometry.y();
        window.moveOrigin(parent.localToWorld(x, y, 0.01));
    }

    private boolean canStartInteracting() {
        var player = Minecraft.getInstance().player;
        return player != null && !player.isUsingItem();
    }

    // ── 内部类型 ─────────────────────────────────────────────────────────────

    public enum KeyboardCaptureMode { NONE, CAPTURE, HARD_CAPTURE }

    public static class PointerCapture {
        public final WFSurface surface;
        public double x, y;
        public HashSet<Integer> pressedButtons = new HashSet<>();

        public PointerCapture(WFSurface surface, double x, double y) {
            this.surface = surface; this.x = x; this.y = y;
        }
    }
}