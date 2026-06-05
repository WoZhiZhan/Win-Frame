package com.wzz.winframe.bridge;

import org.jetbrains.annotations.Nullable;

/**
 * 代表一个 Win32 顶层窗口（对应原版 WLCToplevel）。
 *
 * 窗口请求（minimize / maximize / fullscreen）由 WinEventHook 在 native
 * 层设置 reqXxx 标志，Java 层在 update() 中轮询并处理。
 */
public class WFToplevel extends WFAbstractWindow {

    @Nullable
    public String title;

    @Nullable
    public String appID;

    /** native 层发来的状态变更请求，由 WinFrameBridge.update() 处理后清零。 */
    public ToplevelRequests requests = new ToplevelRequests();

    /** 当前是否处于全屏状态（由 native fullscreened() 反馈）。 */
    public boolean fullscreen = false;

    /** 最大化 / 全屏前保存的尺寸（用于还原）。 */
    @Nullable
    public SurfaceGeometry restoreGeometry = null;

    public WFToplevel(long handle) {
        super(handle);
    }

    public static class ToplevelRequests {
        public boolean minimize    = false;
        public boolean maximize    = false;
        public boolean unmaximize  = false;
        public boolean fullscreen  = false;
        public boolean unfullscreen= false;
    }
}
