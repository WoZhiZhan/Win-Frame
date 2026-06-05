package com.wzz.winframe.desktop;

import org.jetbrains.annotations.Nullable;
import net.minecraft.resources.ResourceLocation;

public class DesktopEntry {

    public final String  appId;
    public @Nullable String  name;
    public @Nullable String  genericName;
    public @Nullable String  exec;
    public           boolean execTerminal;
    public final     String  comment;
    public final     String[] keywords;
    public final     String[] categories;
    public           boolean visible;

    /** 可执行文件路径，用于 AWT 图标提取。 */
    private final String iconSourcePath;

    /** 缓存：首次提取后复用同一 ResourceLocation。 */
    private @Nullable ResourceLocation cachedIcon = null;
    private boolean iconExtracted = false;

    public DesktopEntry(String appId, String name, String genericName, String exec,
                        boolean execTerminal, String comment,
                        String[] keywords, String[] categories,
                        boolean visible, String iconSourcePath) {
        this.appId        = appId != null ? appId : "";
        this.name         = name;
        this.genericName  = genericName;
        this.exec         = exec;
        this.execTerminal = execTerminal;
        this.comment      = comment != null ? comment : "";
        this.keywords     = keywords  != null ? keywords  : new String[0];
        this.categories   = categories!= null ? categories: new String[0];
        this.visible      = visible;
        this.iconSourcePath = iconSourcePath != null ? iconSourcePath
                            : (exec != null ? exec : "");
    }

    /**
     * 返回应用图标的 ResourceLocation。
     *
     * 首次调用时通过 {@link WinIconExtractor} 从 .exe 提取图标，
     * 后续调用直接返回缓存结果（null 表示无图标）。
     */
    @Nullable
    public ResourceLocation getIcon() {
        if (!iconExtracted) {
            iconExtracted = true;
            if (!iconSourcePath.isBlank()) {
                cachedIcon = WinIconExtractor.extractAndRegister(iconSourcePath, appId);
            }
        }
        return cachedIcon;
    }

    @Override
    public String toString() {
        return "DesktopEntry[appId=" + appId + ", name=" + name + ", exec=" + exec + "]";
    }
}
