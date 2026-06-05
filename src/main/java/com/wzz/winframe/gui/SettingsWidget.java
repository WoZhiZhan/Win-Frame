package com.wzz.winframe.gui;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.util.GuiCompat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

public class SettingsWidget extends AbstractWidget {

    public static final int WIDTH = 300, HEIGHT = 30;
    private static final int ELEM_W = 100;

    public final ControlElement control;

    private SettingsWidget(WinFrame mod, ControlElement control, Component label) {
        super(0, 0, WIDTH, HEIGHT, label);
        this.control = control;
    }

    public static SettingsWidget createBooleanWidget(WinFrame mod, String field, Component label) {
        return new SettingsWidget(mod, new BooleanControl(mod, field), label);
    }

    public static SettingsWidget createIntWidget(WinFrame mod, String field, Component label) {
        return new SettingsWidget(mod, new IntControl(mod, field), label);
    }

    @Override
    protected void renderWidget(GuiGraphics ctx, int mx, int my, float pt) {
        Font font = Minecraft.getInstance().font;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        int pad = (h - font.lineHeight) / 2;
        ctx.fill(x, y, x + w, y + h, GuiCompat.black(0.25f));
        ctx.enableScissor(x, y, x + w - ELEM_W - pad, y + h);
        GuiCompat.text(ctx, font, getMessage(), x + pad, y + pad, GuiCompat.white(1f), active);
        ctx.disableScissor();
        int ep = 5, ex = x + w - ELEM_W + ep, ey = y + ep, ew = ELEM_W - ep * 2, eh = h - ep * 2;
        control.setPosSize(ex, ey, ew, eh);
        control.setFocused(isFocused());
        control.render(ctx, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!active || !isMouseOver(mouseX, mouseY)) return false;
        // 1.20.1 无双击事件标志，统一按单击处理
        control.onClick((int) mouseX, (int) mouseY);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return active && control.onKeyPressed(keyCode);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return active && control.onKeyReleased(keyCode);
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput out) {}

    // ── 控件基类 ──────────────────────────────────────────────────────────────

    public abstract static class ControlElement {
        protected final String fieldName;
        protected final WinFrame mod;
        private int x, y, w, h;
        private boolean focused;

        public ControlElement(WinFrame mod, String fieldName) {
            this.mod = mod; this.fieldName = fieldName;
        }

        public void setPosSize(int x, int y, int w, int h) { this.x=x; this.y=y; this.w=w; this.h=h; }
        public void setFocused(boolean f) { this.focused = f; }
        public int getX() { return x; } public int getY() { return y; }
        public int getWidth() { return w; } public int getHeight() { return h; }
        public boolean isFocused() { return focused; }
        public boolean isInside(int tx, int ty) { return tx>=x&&tx<=x+w&&ty>=y&&ty<=y+h; }

        public abstract void render(GuiGraphics ctx, int mx, int my, float pt);
        public void onClick(int mx, int my) {}
        public void onDoubleClick() {}
        public boolean onKeyPressed(int keyCode) { return false; }
        public boolean onKeyReleased(int keyCode) { return false; }
        protected void clickSound() {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
        }

        /** 替代原 KeyEvent.isSelection()：回车/小键盘回车/空格。 */
        protected static boolean isSelection(int keyCode) {
            return keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE;
        }
    }

    // ── Boolean 控件 ──────────────────────────────────────────────────────────

    public static class BooleanControl extends ControlElement {
        public BooleanControl(WinFrame mod, String field) { super(mod, field); }

        private boolean get() { return mod.settingsManager.getBooleanSetting(fieldName); }
        private void toggle() { mod.settingsManager.setBooleanSetting(fieldName, !get()); clickSound(); }

        @Override
        public void render(GuiGraphics ctx, int mx, int my, float pt) {
            Font font = Minecraft.getInstance().font;
            Component text = get() ? Component.literal("ON") : Component.literal("OFF");
            ctx.fill(getX(), getY(), getX()+getWidth(), getY()+getHeight(), GuiCompat.black(0.6f));
            ctx.renderOutline(getX(), getY(), getWidth(), getHeight(), GuiCompat.gray(isFocused() ? 1f : 0.5f));
            GuiCompat.text(ctx, font, text, getX()+getWidth()/2-font.width(text)/2,
                     getY()+getHeight()/2-font.lineHeight/2, GuiCompat.white(1f));
        }

        @Override public void onClick(int mx, int my) { if (isInside(mx, my)) toggle(); }
        @Override public boolean onKeyPressed(int keyCode) { if (isSelection(keyCode)) { toggle(); return true; } return false; }
    }

    // ── Int 控件 ─────────────────────────────────────────────────────────────

    public static class IntControl extends ControlElement {
        private @Nullable String entry = null;

        public IntControl(WinFrame mod, String field) { super(mod, field); }

        private int get()      { return mod.settingsManager.getIntSetting(fieldName); }
        private void set(int v){ mod.settingsManager.setIntSetting(fieldName, v); }

        private void stopEntry() {
            if (entry == null || entry.isEmpty()) { entry = null; return; }
            try { set(Integer.parseInt(entry)); } catch (NumberFormatException ignored) {}
            entry = null;
        }

        @Override
        public void setFocused(boolean f) {
            if (!f && isFocused()) stopEntry();
            super.setFocused(f);
        }

        @Override
        public void render(GuiGraphics ctx, int mx, int my, float pt) {
            Font font = Minecraft.getInstance().font;
            String s = entry == null ? String.valueOf(get()) : entry + "_";
            Component text = Component.literal(s);
            ctx.fill(getX(), getY(), getX()+getWidth(), getY()+getHeight(), GuiCompat.black(0.6f));
            ctx.renderOutline(getX(), getY(), getWidth(), getHeight(), GuiCompat.gray(isFocused() ? 1f : 0.5f));
            GuiCompat.text(ctx, font, text, getX()+getWidth()/2-font.width(text)/2,
                     getY()+getHeight()/2-font.lineHeight/2, GuiCompat.white(1f));
        }

        @Override public void onDoubleClick() { if (entry == null) entry = String.valueOf(get()); }

        @Override
        public boolean onKeyPressed(int keyCode) {
            if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && entry != null) { stopEntry(); return true; }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (entry == null) { entry = ""; return true; }
                if (!entry.isEmpty()) entry = entry.substring(0, entry.length() - 1);
                return true;
            }
            int d = digitFromKey(keyCode);
            if (d >= 0) { entry = (entry == null ? "" : entry) + d; return true; }
            return false;
        }

        private static int digitFromKey(int keyCode) {
            if (keyCode >= GLFW.GLFW_KEY_0 && keyCode <= GLFW.GLFW_KEY_9) return keyCode - GLFW.GLFW_KEY_0;
            if (keyCode >= GLFW.GLFW_KEY_KP_0 && keyCode <= GLFW.GLFW_KEY_KP_9) return keyCode - GLFW.GLFW_KEY_KP_0;
            return -1;
        }
    }
}
