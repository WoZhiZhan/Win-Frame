package com.wzz.winframe.bridge;

import org.jetbrains.annotations.Nullable;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.render.BufferTexture;
import com.wzz.winframe.render.BufferTexture.ShmBufferTexture;

/**
 * 代表一块 Win32 窗口截图缓冲区表面（对应原版 WLCSurface）。
 * Windows 版与原版的主要差异：
 * - 没有 DMA-BUF / EGL Image；只有 SHM（PrintWindow DIB）路径
 * - 没有 wl_viewporter；width/height 直接来自截图尺寸
 * - 没有子 surface 树；每个窗口只有一个表面节点
 */
public class WFSurface {

    // handle == 0 时表示该 surface 已不存在
    private long handle;

    // 用于 update() 循环的访问标记（native 层通过 updateSurfaceTree 设置）
    protected boolean visited;

    @Nullable
    private BufferTexture buffer = null;

    // Windows 版无子 surface 树，但保留字段以兼容渲染管线
    @Nullable
    protected WFSurface nextChild = null;
    @Nullable
    protected WFSurface prevChild = null;

    protected long parentHandle = 0;
    @Nullable
    protected WFSurface parent = null;

    private int width  = 0;
    private int height = 0;

    // Surface-local 相对偏移（Windows 版弹出窗口用）
    protected int xoff = 0;
    protected int yoff = 0;

    // 累积偏移（由 calculateSubpos 计算）
    public int xSubpos = 0;
    public int ySubpos = 0;

    protected WFSurface(long handle) {
        this.handle = handle;
    }

    protected long getHandle() { return handle; }

    protected long takeHandle() {
        long old = handle;
        handle = 0;
        return old;
    }

    public boolean isAlive() { return handle != 0; }

    // ── 缓冲区挂载 ────────────────────────────────────────────────────────────

    /**
     * 挂载来自 PrintWindow 的 SHM 缓冲区（native 层调用）。
     * ptr 是 top-down 32bpp BGRA DIB 的像素数组首地址（JVM 外内存）。
     */
    protected void attachShmBuffer(long ptr, int width, int height, int format, int stride) {
        // 关键优化：尺寸/格式不变时复用现有纹理，只更新像素（glTexSubImage2D），
        // 避免每帧 release + new（glTexImage2D 重建显存），这是主菜单卡顿的元凶之一。
        if (buffer instanceof ShmBufferTexture shm
                && buffer.width == width && buffer.height == height && buffer.format == format) {
            shm.update(ptr, stride);
        } else {
            if (buffer != null) buffer.release();
            buffer = new ShmBufferTexture(ptr, width, height, format, stride);
        }
        this.width  = width;
        this.height = height;
    }

    /**
     * Windows 版不使用单像素缓冲区，但保留接口以防 native 层误调用。
     */
    protected void attachSinglePixelBuffer(byte r, byte g, byte b, byte a) {
        if (buffer != null) buffer.release();
        // 用 1×1 SHM 作为占位（不实际渲染）
        this.width = this.height = 1;
    }

    protected void removeBuffer() {
        buffer = null;
        width  = 0;
        height = 0;
    }

    // ── 尺寸查询 ──────────────────────────────────────────────────────────────

    public int width()  { return width;  }
    public int height() { return height; }

    // ── 缓冲区访问 ────────────────────────────────────────────────────────────

    @Nullable
    public BufferTexture getBuffer() { return buffer; }

    // ── 子 surface 链表（Windows 版单节点，仅 root 有效） ──────────────────────

    @Nullable public WFSurface getParent()   { return parent;    }
    @Nullable public WFSurface getNextChild(){ return nextChild; }
    @Nullable public WFSurface getPrevChild(){ return prevChild; }

    /** Windows 版无 viewport，始终返回 null。 */
    @Nullable
    public ViewportSource getViewportSource() { return null; }

    // ── 内部类 ────────────────────────────────────────────────────────────────

    /** viewport source 占位（Windows 版始终为 null，保留以兼容渲染接口） */
    public static final class ViewportSource {
        public final double x, y, width, height;
        public ViewportSource(double x, double y, double width, double height) {
            this.x = x; this.y = y; this.width = width; this.height = height;
        }
    }
}
