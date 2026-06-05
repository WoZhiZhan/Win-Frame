package com.wzz.winframe.gui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.wzz.winframe.desktop.DesktopEntry;
import com.wzz.winframe.util.GuiCompat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 1.20.1 移植：原继承 AbstractContainerWidget（1.20.2+ 才有），这里改为继承
 * AbstractWidget 并自行管理子控件与滚动。滚动条改为纯色手绘（原用 1.20.2+ 的
 * blitSprite + GUI sprite 系统）。
 */
public class AppListWidget extends AbstractWidget {

    private static final int SLOT_GAPS = 2;
    public static final int ELEMENT_WIDTH  = 202;
    public static final int ELEMENT_HEIGHT = 34;
    public static final int DEFAULT_WIDTH  = ELEMENT_WIDTH + 14;

    private final ArrayList<AppWidget> children = new ArrayList<>();
    private final Consumer<DesktopEntry> launchAction;
    private int maxScroll = 0, scroll = 0, contentHeight = 0;
    private GuiEventListener focused = null;

    public AppListWidget(Consumer<DesktopEntry> launchAction, Component title) {
        super(0, 0, 0, 0, title);
        this.launchAction = launchAction;
    }

    // 1.20.1 AbstractWidget 无 setRectangle
    public void setRectangle(int w, int h, int x, int y) {
        this.setWidth(w); this.setHeight(h); this.setX(x); this.setY(y);
    }
    public int getBottom() { return getY() + getHeight(); }

    public void setEntries(List<DesktopEntry> entries) {
        children.clear();
        for (DesktopEntry e : entries) children.add(new AppWidget(e, launchAction));
        scroll = 0; rearrange();
    }

    private void rearrange() {
        contentHeight = children.size() * (ELEMENT_HEIGHT + SLOT_GAPS) - SLOT_GAPS;
        maxScroll = Math.max(contentHeight - height, 0);
        scroll = Mth.clamp(scroll, 0, maxScroll);
        int y = getY() - scroll;
        for (int i = 0; i < children.size(); i++) {
            AppWidget w = children.get(i);
            w.setRectangle(ELEMENT_WIDTH, ELEMENT_HEIGHT,
                getX(),
                y + i * (ELEMENT_HEIGHT + SLOT_GAPS));
        }
    }

    public void setSize(int w, int h) { setWidth(w + 14); setHeight(h); }

    private void scrollTo(AppWidget w) {
        if (w.getY() >= getY() && w.getBottom() <= getBottom()) return;
        int top = children.isEmpty() ? 0 : children.get(0).getY();
        scroll = (w.getBottom() > getBottom())
                ? w.getBottom() - top - height
                : w.getY() - top;
        scroll = Mth.clamp(scroll, 0, maxScroll);
    }

    public void setFocused(GuiEventListener l) {
        this.focused = l;
        if (l instanceof AppWidget a) scrollTo(a);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollDelta) {
        scroll = Mth.clamp(scroll - (int) scrollDelta * 10, 0, maxScroll);
        return true;
    }

    @Override
    protected void renderWidget(GuiGraphics ctx, int mx, int my, float pt) {
        rearrange();
        int x = getX(), y = getY(), w = ELEMENT_WIDTH, h = getHeight();
        ctx.renderOutline(x - 1, y - 1, w + 2, h + 2, Color.black.getRGB());
        ctx.renderOutline(x - 2, y - 2, w + 4, h + 4, Color.black.getRGB());
        ctx.enableScissor(x, y, x + w, y + h);
        for (AppWidget child : children) child.render(ctx, mx, my, pt);
        ctx.disableScissor();

        // 手绘滚动条（替代 blitSprite + widget/scroller sprite）
        int sx = x + w + 8, sy = y - 2, sw = 6, sh = h + 4;
        int size = contentHeight <= h ? sh : Math.round(h / (float) contentHeight * sh);
        int pos  = contentHeight <= h ? 0  : Math.round(scroll / (float) contentHeight * sh);
        ctx.fill(sx, sy, sx + sw, sy + sh, GuiCompat.argb(255, 30, 30, 30));            // 轨道
        ctx.fill(sx, sy + pos, sx + sw, sy + pos + size, GuiCompat.argb(255, 160, 160, 160)); // 滑块
        ctx.renderOutline(sx, sy + pos, sw, size, GuiCompat.argb(255, 90, 90, 90));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        int sy = getY() - 2, sh = getHeight() + 4;
        scroll = Mth.clamp((int)(((mouseY - sy) / (double) sh) * contentHeight - height / 2d), 0, maxScroll);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int sx = getX() + ELEMENT_WIDTH + 8, sy = getY() - 2, sw = 6, sh = getHeight() + 4;
        if (mouseX >= sx && mouseX <= sx + sw && mouseY >= sy && mouseY <= sy + sh) return true;
        // 转发给可见子控件
        for (AppWidget child : children) {
            if (child.getY() >= getY() && child.getBottom() <= getBottom()
                && child.mouseClicked(mouseX, mouseY, button)) {
                setFocused(child);
                return true;
            }
        }
        return false;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput out) {}

    public List<? extends GuiEventListener> children() { return children; }
}
