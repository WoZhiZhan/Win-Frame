package com.wzz.winframe.bridge;

import org.jetbrains.annotations.Nullable;

/**
 * 代表一个 Win32 弹出窗口（子窗口 / 对话框），对应原版 WLCPopup。
 * offsetX / offsetY 是相对于 owner 顶层窗口客户区左上角的偏移（像素）。
 */
public class WFPopup extends WFAbstractWindow {

    @Nullable
    protected WFAbstractWindow parent = null;

    /** native 层返回的 owner 句柄，稍后解析为 parent 对象。 */
    protected long parentHandle = 0;

    public int offsetX = 0;
    public int offsetY = 0;

    public WFPopup(long handle) {
        super(handle);
    }

    public WFAbstractWindow getParent() { return parent; }
}
