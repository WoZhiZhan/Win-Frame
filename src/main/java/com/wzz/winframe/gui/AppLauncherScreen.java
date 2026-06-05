package com.wzz.winframe.gui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.desktop.DesktopEntry;
import com.wzz.winframe.util.GuiCompat;

import com.wzz.winframe.util.ResourceUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class AppLauncherScreen extends Screen {

    private final WinFrame mod;
    private AppListWidget list;
    private CategorySelectorWidget categorySelector;
    private EditBox searchBox;
    private Component header = Component.literal("All Apps");
    private ArrayList<Category> categories;

    public AppLauncherScreen(WinFrame mod) {
        super(Component.literal("App Launcher"));
        this.mod = mod;
    }

    @Override
    protected void init() {
        int lw = AppListWidget.ELEMENT_WIDTH, lh = 170;
        int lx = width / 2 - lw / 2, ly = height / 2 - lh / 2;

        list = new AppListWidget(this::launch, Component.literal("App List"));
        list.setRectangle(lw, lh, lx, ly);
        addRenderableWidget(list);

        searchBox = new EditBox(font, lx, ly - 25, lw, 20, Component.literal("Search"));
        searchBox.setResponder(this::filterBySearch);
        addRenderableWidget(searchBox);
        setInitialFocus(searchBox);

        buildCategories();

        int cellSize = 19, catW = cellSize * 2;
        List<CategorySelectorWidget.Entry> catEntries = categories.stream()
                .map(c -> new CategorySelectorWidget.Entry(c.title(), c.icon())).toList();
        categorySelector = new CategorySelectorWidget(Component.literal("Categories"),
                this::filterByCategory, catEntries);
        categorySelector.setElementSize(cellSize);
        categorySelector.setRectangle(catW, lh + 25, lx - catW - 10, ly - 25);
        addRenderableWidget(categorySelector);

        filterBySearch(null);
    }

    private void clearSearch() {
        searchBox.setResponder(null);
        searchBox.setValue("");
        searchBox.setResponder(this::filterBySearch);
    }

    private void filterByCategory(int idx) {
        clearSearch();
        if (idx < 0 || mod.desktopManager == null) return;
        Category cat = categories.get(idx);
        List<DesktopEntry> entries = mod.desktopManager.getEntries().stream()
                .filter(e -> e.visible).toList();
        list.setEntries(entries);
        header = cat.title();
    }

    private int score(String hay, String needle) {
        if (hay == null || needle == null) return 0;
        hay = hay.toLowerCase(); needle = needle.toLowerCase();
        if (hay.equals(needle)) return 3;
        if (hay.startsWith(needle)) return 2;
        if (hay.contains(needle)) return 1;
        return 0;
    }

    private int entryScore(DesktopEntry e, String q) {
        if (!e.visible) return -1;
        return 3 * score(e.name, q) + score(e.comment, q) + score(e.genericName, q) + score(e.exec, q);
    }

    private void filterBySearch(String filter) {
        categorySelector.unselect();
        if (mod.desktopManager == null) { list.setEntries(List.of()); return; }
        List<DesktopEntry> all = mod.desktopManager.getEntries();
        List<DesktopEntry> entries;
        if (filter == null || filter.isBlank()) {
            entries = all.stream().filter(e -> e.visible).toList();
            header = Component.literal("All Apps");
        } else {
            entries = all.stream()
                    .map(e -> new int[]{entryScore(e, filter), all.indexOf(e)})
                    .filter(r -> r[0] > 0)
                    .sorted((a, b) -> b[0] - a[0])
                    .map(r -> all.get(r[1]))
                    .toList();
            header = Component.literal("Search");
        }
        list.setEntries(entries);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return searchBox.keyPressed(keyCode, scanCode, modifiers) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        return searchBox.charTyped(c, modifiers) || super.charTyped(c, modifiers);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics ctx, int mx, int my, float f) {
        this.renderBackground(ctx);
        super.render(ctx, mx, my, f);
        if (searchBox.getY() >= 5 + font.lineHeight + 5)
            GuiCompat.text(ctx, font, header, width / 2 - font.width(header) / 2, 5, Color.white.getRGB());
    }

    public void launch(DesktopEntry entry) {
        mod.bridge.execApp(entry.exec != null ? entry.exec : entry.appId);
        onClose();
    }

    private void buildCategories() {
        categories = new ArrayList<>();
        String ns = WinFrame.MOD_ID;
        categories.add(new Category("System",      Component.literal("System"),      ResourceUtil.createInstance(ns, "categories/system")));
        categories.add(new Category("Network",     Component.literal("Network"),     ResourceUtil.createInstance(ns, "categories/network")));
        categories.add(new Category("Development", Component.literal("Development"), ResourceUtil.createInstance(ns, "categories/development")));
        categories.add(new Category("Office",      Component.literal("Office"),      ResourceUtil.createInstance(ns, "categories/office")));
        categories.add(new Category("Game",        Component.literal("Games"),       ResourceUtil.createInstance(ns, "categories/game")));
        categories.add(new Category("Utility",     Component.literal("Utility"),     ResourceUtil.createInstance(ns, "categories/utility")));
    }

    private record Category(String name, Component title, ResourceLocation icon) {}
}
