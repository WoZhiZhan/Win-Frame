package com.wzz.winframe.desktop;

/**
 * 从 native 层（.lnk 解析）返回的原始桌面入口数据。
 *
 * Windows 版比原版 XDG 版本字段更少（无 execTerminal / keywords / categories），
 * 构造器提供两种重载以兼容 native 层的两种调用形式。
 */
public class RawDesktopEntry {

    /** 应用 ID（通常为可执行文件名，不含扩展名） */
    public final String appId;
    /** 显示名称（来自 .lnk 文件名） */
    public final String name;
    /** 描述（来自 .lnk Description 字段） */
    public final String comment;
    /** 可执行路径 */
    public final String exec;
    /** 图标来源路径（通常与 exec 相同） */
    public final String iconPath;

    /** 全参数构造（native 层 parse_lnk_to_entry 调用此构造器）。 */
    public RawDesktopEntry(String name, String exec, String comment, String iconPath) {
        // appId 从 exec 路径中提取文件名
        this.name     = name != null ? name : "";
        this.exec     = exec != null ? exec : "";
        this.comment  = comment != null ? comment : "";
        this.iconPath = iconPath != null ? iconPath : exec != null ? exec : "";

        // 从 exec 提取 appId（去除路径和 .exe 后缀）
        String id = this.exec;
        int slash = Math.max(id.lastIndexOf('\\'), id.lastIndexOf('/'));
        if (slash >= 0) id = id.substring(slash + 1);
        int dot = id.lastIndexOf('.');
        if (dot >= 0) id = id.substring(0, dot);
        this.appId = id.isEmpty() ? this.name : id;
    }

    /** 兼容原版 XDG 格式的完整构造器（由 WinDesktopManager 调用）。 */
    public RawDesktopEntry(String appId, String name, String genericName, String exec,
                           boolean execTerminal, String comment,
                           String[] keywords, String[] categories,
                           boolean visible, String iconPath) {
        this.appId    = appId   != null ? appId   : name;
        this.name     = name    != null ? name    : "";
        this.exec     = exec    != null ? exec    : "";
        this.comment  = comment != null ? comment : "";
        this.iconPath = iconPath!= null ? iconPath: exec != null ? exec : "";
    }
}
