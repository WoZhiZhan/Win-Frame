package com.wzz.winframe;

import org.jetbrains.annotations.Nullable;

/**
 * 光标形状枚举（与原版保持一致，id 对应 Wayland cursor-shape 协议值）。
 * Windows 版：native 层始终返回 -1（无法远程查询他进程光标），
 * 故 getCursorShape() 通常为 null，Minecraft 光标正常显示。
 */
public enum CursorShape {

    HIDE(0),
    DEFAULT(1),
    HELP(3),
    POINTER(4),
    WAIT(6),
    TEXT(9),
    VERTICAL_TEXT(10),
    E_RESIZE(18),
    N_RESIZE(19),
    NE_RESIZE(20),
    NW_RESIZE(21),
    S_RESIZE(22),
    SE_RESIZE(23),
    SW_RESIZE(24),
    W_RESIZE(25),
    EW_RESIZE(26),
    NS_RESIZE(27),
    NESW_RESIZE(28),
    NWSE_RESIZE(29),
    COL_RESIZE(30),
    ROW_RESIZE(31),
    ZOOM_IN(33),
    ZOOM_OUT(34),
    ALL_RESIZE(36);

    public final int id;

    CursorShape(int id) { this.id = id; }

    @Nullable
    public static CursorShape fromId(int id) {
        for (CursorShape s : values()) if (s.id == id) return s;
        return null;
    }
}
