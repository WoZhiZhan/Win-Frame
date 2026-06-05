package com.wzz.winframe.gui;

import java.awt.Color;
import java.util.ArrayList;

import org.jetbrains.annotations.Nullable;

import com.wzz.winframe.util.GuiCompat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public abstract class SelectorWidget<T> extends AbstractWidget {

    private ArrayList<SelectorButton<T>> buttons = new ArrayList<>();
    private T selected = null;

    @SuppressWarnings("unchecked")
    public SelectorWidget(int x, int y, int width, int height) {
        super(x, y, width, height, Component.empty());
        setEntries((T[]) new Object[0]);
    }

    private int unrestrictedButtonWidth() { return getWidth() / 5; }

    public void setEntries(T[] entries) {
        buttons.clear();
        int x = getX(), y = getY(), h = getHeight();
        if (entries.length == 0) {
            SelectorButton<T> b = new SelectorButton<>(this, x, y, unrestrictedButtonWidth(), h);
            b.element = null; buttons.add(b);
        } else {
            for (T entry : entries) {
                SelectorButton<T> b = new SelectorButton<>(this, x, y, unrestrictedButtonWidth(), h);
                b.element = entry; buttons.add(b);
            }
        }
        selectionCheck(); arrangeButtons();
    }

    private void arrangeButtons() {
        int x = getX(), w = getWidth(), h = getHeight(), bw = unrestrictedButtonWidth();
        if (buttons.size() * bw > w) bw = w / buttons.size();
        for (SelectorButton<T> b : buttons) {
            b.setX(x); b.setY(getY()); b.setWidth(bw); b.setHeight(h); x += bw;
        }
    }

    public abstract Component titleForElement(T element);
    public abstract @Nullable ResourceLocation iconForElement(T element);
    public abstract boolean elementDimColor(T element);

    public T selection() { return selected; }

    private void selectionCheck() {
        if (buttons.stream().noneMatch(b -> b.element == selected)) selected = null;
    }

    public void select(T element) { this.selected = element; selectionCheck(); }

    @Override
    protected void renderWidget(GuiGraphics ctx, int mx, int my, float pt) {
        for (SelectorButton<T> b : buttons) {
            b.visible  = this.visible;
            b.selected = b.element == selected;
            if (b.element != null) {
                b.setMessage(titleForElement(b.element));
                b.dimColor = elementDimColor(b.element);
                b.icon = iconForElement(b.element);
            } else { b.setMessage(Component.empty()); b.dimColor = false; b.icon = null; }
            b.render(ctx, mx, my, pt);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!(active && visible)) return false;
        for (SelectorButton<T> b : buttons) if (b.mouseClicked(mouseX, mouseY, button)) return true;
        return false;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput out) {}

    // ── 选择按钮：改为继承 AbstractWidget，纯色手绘背景 ──────────────────────
    private static class SelectorButton<T> extends AbstractWidget {
        private final SelectorWidget<T> owner;
        public T element = null;
        public boolean selected = false, dimColor = false;
        public @Nullable ResourceLocation icon = null;

        public SelectorButton(SelectorWidget<T> w, int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty());
            this.owner = w;
        }

        @Override
        public void onClick(double mx, double my) {
            owner.select(element);
        }

        @Override
        protected void renderWidget(GuiGraphics ctx, int i, int j, float f) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            Color color = dimColor ? Color.lightGray : Color.white;
            Font font = Minecraft.getInstance().font;
            // 纯色手绘按钮背景：选中亮、悬停中、默认暗；统一加边框
            int bg = selected ? GuiCompat.argb(255, 90, 90, 90)
                   : isHoveredOrFocused() ? GuiCompat.argb(255, 70, 70, 70)
                   : GuiCompat.argb(255, 50, 50, 50);
            ctx.fill(x, y, x + w, y + h, bg);
            ctx.renderOutline(x, y, w, h, GuiCompat.argb(255, 20, 20, 20));

            ctx.enableScissor(x + 2, y, x + w - 2, y + h);
            int xoff = x + 2, iconSize = h - 4;
            if (icon != null) {
                GuiCompat.blitUV(ctx, icon, xoff, y + 2, xoff + iconSize, y + 2 + iconSize, 0f, 1f, 0f, 1f);
                xoff += iconSize + 2;
            }
            GuiCompat.text(ctx, font, getMessage(), xoff, y + h / 2 - font.lineHeight / 2, color.getRGB());
            ctx.disableScissor();
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput out) {}
    }
}
