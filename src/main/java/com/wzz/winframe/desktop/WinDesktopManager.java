package com.wzz.winframe.desktop;

import java.util.ArrayList;
import java.util.List;

import com.wzz.winframe.WinFrame;

/**
 * Windows 桌面应用入口管理器（对应原版 XDGDesktopManager）。
 *
 * 通过 native loadDesktopEntries() 枚举 Start Menu 中的 .lnk 快捷方式。
 * 图标暂时使用可执行文件路径（后续可接入 ExtractIconEx）。
 */
public class WinDesktopManager {

    private final WinFrame mod;

    private final List<DesktopEntry> entries = new ArrayList<>();

    public WinDesktopManager(WinFrame mod) {
        this.mod = mod;
        refresh();
    }

    // ── 刷新入口列表 ──────────────────────────────────────────────────────────

    public void refresh() {
        entries.clear();
        try {
            RawDesktopEntry[] raw = mod.bridge.loadSystemDesktopEntries();
            if (raw == null) return;

            for (RawDesktopEntry r : raw) {
                if (r == null) continue;
                DesktopEntry entry = new DesktopEntry(
                        r.appId, r.name,
                        /* genericName */ "",
                        r.exec,
                        /* execTerminal */ false,
                        r.comment,
                        /* keywords */ new String[0],
                        /* categories */ new String[0],
                        /* visible */ true,
                        r.iconPath
                );
                entries.add(entry);
            }

            WinFrame.LOGGER.info("[WinFrame] Loaded {} desktop entries from Start Menu", entries.size());
        } catch (Exception e) {
            WinFrame.LOGGER.error("[WinFrame] Failed to load desktop entries", e);
        }
    }

    // ── 查询 ─────────────────────────────────────────────────────────────────

    public List<DesktopEntry> getEntries() {
        return entries;
    }

    public List<DesktopEntry> search(String query) {
        if (query == null || query.isBlank()) return entries;
        String lower = query.toLowerCase();
        return entries.stream()
                .filter(e -> (e.name != null && e.name.toLowerCase().contains(lower))
                          || (e.appId != null && e.appId.toLowerCase().contains(lower))
                          || (e.comment != null && e.comment.toLowerCase().contains(lower)))
                .toList();
    }

    // ── 启动 ─────────────────────────────────────────────────────────────────

    public boolean launch(DesktopEntry entry) {
        if (entry == null || entry.exec == null || entry.exec.isBlank()) return false;
        WinFrame.LOGGER.info("[WinFrame] Launching: {} ({})", entry.name, entry.exec);
        return mod.bridge.execApp(entry.exec);
    }
}
