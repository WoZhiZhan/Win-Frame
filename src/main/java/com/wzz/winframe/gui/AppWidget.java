package com.wzz.winframe.gui;

import java.awt.Color;
import java.util.function.Consumer;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.desktop.DesktopEntry;
import com.wzz.winframe.util.GuiCompat;

import com.wzz.winframe.util.ResourceUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

public class AppWidget extends AbstractWidget {

    private static final ResourceLocation SLOT_BG =
            ResourceUtil.createInstance(WinFrame.MOD_ID, "textures/gui/slot_thingy.png");
    private static final ResourceLocation SLOT_SEL =
            ResourceUtil.createInstance(WinFrame.MOD_ID, "textures/gui/slot_thingy_selected_overlay.png");

    public final DesktopEntry entry;
    private final Consumer<DesktopEntry> launchAction;
    private final Font font;

    public AppWidget(DesktopEntry entry, Consumer<DesktopEntry> launchAction) {
        super(0, 0, 0, 0, Component.literal(title(entry)));
        this.entry = entry; this.launchAction = launchAction;
        this.font = Minecraft.getInstance().font;
    }

    private static String title(DesktopEntry e) { return e.name != null ? e.name : e.appId; }

    @Override
    protected void renderWidget(GuiGraphics ctx, int mx, int my, float pt) {
        int x = getX() + 1, y = getY() + 1, w = getWidth() - 2, h = getHeight() - 2;
        boolean sel = isFocused();
        GuiCompat.blitUV(ctx, SLOT_BG, x, y, x + w, y + h, 0f, 1f, 0f, 1f);
        if (sel) GuiCompat.blitUV(ctx, SLOT_SEL, x - 1, y - 1, x + w + 1, y + h + 1, 0f, 1f, 0f, 1f);

        ResourceLocation icon = entry.getIcon();
        int iconSize = icon != null ? h - 10 : 0;
        MutableComponent text = Component.literal(title(entry));
        if (isHoveredOrFocused()) text = text.withStyle(ChatFormatting.UNDERLINE);

        ctx.enableScissor(x + 4, y + 4, x + w - 4, y + h - 4);
        if (icon != null) GuiCompat.blitUV(ctx, icon, x + 5, y + 5, x + 5 + iconSize, y + 5 + iconSize, 0f, 1f, 0f, 1f);
        GuiCompat.text(ctx, font, text, x + 5 + iconSize + 5, y + h / 2 - font.lineHeight / 2, Color.white.getRGB());
        ctx.disableScissor();

        if (sel) {
            ctx.renderOutline(x - 1, y - 1, w + 2, h + 2, Color.white.getRGB());
            ctx.fill(x + 4, y + 4, x + w - 4, y + h - 4, GuiCompat.argb(64, 0, 0, 0));
        }
    }

    public void launch() { launchAction.accept(entry); }

    // 1.20.1 AbstractWidget 无这些方法，自行补充
    public void setRectangle(int w, int h, int x, int y) {
        this.setWidth(w); this.setHeight(h); this.setX(x); this.setY(y);
    }
    public int getBottom() { return getY() + getHeight(); }
    public int getRight()  { return getX() + getWidth(); }

    @Override
    public void onClick(double mouseX, double mouseY) { launch(); }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!visible || !active) return false;
        // 对应原 event.isSelection()：回车 / 数字键盘回车 / 空格
        if (keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER
            && keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER
            && keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE) return false;
        launch(); return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
}
