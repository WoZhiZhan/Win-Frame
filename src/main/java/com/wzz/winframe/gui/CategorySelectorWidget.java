package com.wzz.winframe.gui;

import java.util.List;
import java.util.function.Consumer;

import com.wzz.winframe.util.GuiCompat;

import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class CategorySelectorWidget extends AbstractWidget {

    private int selected = -1;
    private final List<Entry> entries;
    private int elementSize;
    private final Consumer<Integer> selectAction;

    public CategorySelectorWidget(Component title, Consumer<Integer> selectAction, List<Entry> entries) {
        super(0, 0, 0, 0, title);
        this.selectAction = selectAction; this.entries = entries;
    }

    public void setElementSize(int s) { this.elementSize = s; }
    public int  getSelected()         { return selected; }
    public void select(int idx)       { selected = idx; selectAction.accept(idx); }
    public void unselect()            { selected = -1; }

    // 1.20.1 AbstractWidget 无 setRectangle，自行补充
    public void setRectangle(int w, int h, int x, int y) {
        this.setWidth(w); this.setHeight(h); this.setX(x); this.setY(y);
    }

    @Override public ComponentPath nextFocusPath(FocusNavigationEvent e) { return null; }

    private int elementsPerColumn() { return getHeight() / elementSize; }
    private int idxPosX(int i) { return getX() + (entries.size()-1)/elementsPerColumn()*elementSize - i/elementsPerColumn()*elementSize; }
    private int idxPosY(int i) { return getY() + (i % elementsPerColumn()) * elementSize; }

    @Override
    protected void renderWidget(GuiGraphics ctx, int mx, int my, float pt) {
        for (int i = 0; i < entries.size(); i++) {
            int bx = idxPosX(i), by = idxPosY(i);
            // 纯色手绘按钮背景：选中高亮，否则暗底，统一边框
            int bg = (i == selected) ? GuiCompat.argb(255, 90, 90, 90) : GuiCompat.argb(255, 50, 50, 50);
            ctx.fill(bx, by, bx + elementSize, by + elementSize, bg);
            ctx.renderOutline(bx, by, elementSize, elementSize, GuiCompat.argb(255, 20, 20, 20));
            // 图标
            GuiCompat.blitUV(ctx, entries.get(i).icon(), bx + 2, by + 2, bx + 2 + 15, by + 2 + 15, 0f, 1f, 0f, 1f);
            // 悬停 tooltip：1.20.1 没有 setTooltipForNextFrame，用 widget 级 setTooltip
            if (mx > bx && my > by && mx < bx + elementSize && my < by + elementSize) {
                setTooltip(Tooltip.create(entries.get(i).title()));
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int i = 0; i < entries.size(); i++) {
            int bx = idxPosX(i), by = idxPosY(i);
            if (mouseX > bx && mouseY > by && mouseX < bx+elementSize && mouseY < by+elementSize) {
                select(i); return true;
            }
        }
        return false;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput out) {}

    public record Entry(Component title, ResourceLocation icon) {}
}
