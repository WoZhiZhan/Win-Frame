package com.wzz.winframe.bridge;

import org.jetbrains.annotations.Nullable;

import com.wzz.winframe.render.WindowFramebuffer;

/**
 * 顶层窗口和弹出窗口的公共抽象基类（对应原版 WLCAbstractWindow）。
 */
public abstract class WFAbstractWindow {

    private long handle;

    @Nullable
    protected WFSurface surface;

    @Nullable
    protected WFSurface lastChild;

    protected boolean wasMapped = false;

    public SurfaceGeometry geometry = new SurfaceGeometry(0, 0, 0, 0);

    @Nullable
    public WindowFramebuffer framebuffer = null;

    public WFAbstractWindow(long handle) {
        this.handle = handle;
    }

    public long getHandle() { return handle; }

    protected long takeHandle() {
        long old = handle;
        handle = 0;
        return old;
    }

    public boolean isAlive() { return handle != 0; }

    public WFSurface getSurfaceTree()     { return surface;    }
    public WFSurface getSurfaceTreeLast() { return lastChild;  }

    /**
     * 窗口被认为"已映射"（可见）当且仅当：
     * 句柄有效 且 根 surface 已挂载缓冲区。
     */
    public boolean isMapped() {
        return isAlive() && surface != null && surface.getBuffer() != null;
    }

    public static record SurfaceGeometry(int x, int y, int width, int height) {}
}
