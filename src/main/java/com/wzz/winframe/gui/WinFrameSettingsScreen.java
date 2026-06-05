package com.wzz.winframe.gui;

import java.util.ArrayList;

import com.wzz.winframe.WinFrame;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 1.20.1 移植：WinFrame 设置界面。
 * 原版用 ScrollableLayout（1.20.2+，1.20.1 无）+ StringWidget + LinearLayout。
 * settings 项很少（3 项），改为简单手动垂直布局，无需滚动。
 */
public class WinFrameSettingsScreen extends Screen {

    private final WinFrame mod;
    private final ArrayList<SettingsWidget> settingsWidgets = new ArrayList<>();

    public WinFrameSettingsScreen(WinFrame mod) {
        super(Component.literal("WinFrame Settings"));
        this.mod = mod;
    }

    @Override
    protected void init() {
        buildSettings();

        int x = width / 2 - SettingsWidget.WIDTH / 2;
        int y = 50;
        int gap = 4;
        for (SettingsWidget w : settingsWidgets) {
            w.setX(x);
            w.setY(y);
            addRenderableWidget(w);
            y += SettingsWidget.HEIGHT + gap;
        }
    }

    @Override
    public void render(GuiGraphics ctx, int mx, int my, float pt) {
        this.renderBackground(ctx);
        super.render(ctx, mx, my, pt);
        // 标题居中（替代原版 StringWidget header）
        ctx.drawCenteredString(font, title, width / 2, 25, 0xFFFFFFFF);
    }

    private void addInt(String field, Component label) {
        settingsWidgets.add(SettingsWidget.createIntWidget(mod, field, label));
    }

    private void addBool(String field, Component label) {
        settingsWidgets.add(SettingsWidget.createBooleanWidget(mod, field, label));
    }

    private void buildSettings() {
        settingsWidgets.clear();
        addInt ("pixelsPerBlock",     Component.literal("Window pixels per block"));
        addBool("windowAntialiasing", Component.literal("Window antialiasing (RGSS)"));
        addBool("translucencyHotfix", Component.literal("Translucency alpha hotfix"));
    }
}
