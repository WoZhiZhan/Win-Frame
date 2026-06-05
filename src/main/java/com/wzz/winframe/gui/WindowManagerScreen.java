package com.wzz.winframe.gui;

import java.awt.Color;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;

import org.lwjgl.glfw.GLFW;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.bridge.WFAbstractWindow;
import com.wzz.winframe.bridge.WFPopup;
import com.wzz.winframe.bridge.WFSurface;
import com.wzz.winframe.bridge.WFToplevel;
import com.wzz.winframe.bridge.WinFrameBridge.Size;
import com.wzz.winframe.desktop.DesktopEntry;
import com.wzz.winframe.grabs.WindowGrab;
import com.wzz.winframe.render.RenderUtils;
import com.wzz.winframe.render.WindowFramebuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;

public class WindowManagerScreen extends Screen {

    private final WinFrame mod;

    private SelectorWidget<WFToplevel> selector;
    private final ArrayList<Button> buttons = new ArrayList<>();
    private Button grabButton, resizeButton, hideButton, pinButton, itemButton, refreshButton;

    private boolean resizeMode = false;
    private WFToplevel resizeToplevel = null;
    private double resizeLastX = Double.NaN, resizeLastY = Double.NaN;
    private int resizeWidth = -1, resizeHeight = -1;

    private final int margin = 3, leftMargin = 30, topMargin = 40;
    private int areaWidth, areaHeight, guiScale;

    private WFToplevel focused = null, lastFocused = null;
    private WFToplevel lastFocusSent = null;  // 上次已发给 native 的焦点，避免每帧 SetForegroundWindow
    public final ArrayList<WindowElement> windows = new ArrayList<>();
    private ImplicitGrab implicitGrab = null;

    public WindowManagerScreen(WinFrame mod) {
        super(Component.literal("Window Manager"));
        this.mod = mod;
    }

    @Override
    protected void init() {
        areaWidth = width - margin - leftMargin;
        areaHeight = height - margin - topMargin;
        int bw = width / 3 - 5, bh = 17;

        selector = new SelectorWidget<>(leftMargin - 1, topMargin - 17, areaWidth + 2, 17) {
            @Override
            public Component titleForElement(WFToplevel t) {
                return Component.literal(Optional.ofNullable(t.title).or(() -> Optional.ofNullable(t.appID)).orElse(""));
            }

            @Override
            public boolean elementDimColor(WFToplevel t) {
                return !mod.hasDisplayFor(t);
            }

            @Override
            public ResourceLocation iconForElement(WFToplevel t) {
                if (mod.desktopManager == null) return null;
                DesktopEntry e = mod.desktopManager.getEntries().stream()
                        .filter(de -> de.appId != null && de.appId.equalsIgnoreCase(t.appID))
                        .findFirst().orElse(null);
                return e != null ? e.getIcon() : null;
            }
        };
        addRenderableWidget(selector);

        grabButton = Button.builder(Component.literal("Grab"), this::onGrab).pos(width - bw - margin + 1, margin).size(bw, bh).build();
        resizeButton = Button.builder(Component.literal("Resize"), this::onResize).pos(width / 2 - bw / 2, margin).size(bw, bh).build();

        hideButton = Button.builder(Component.literal("Hide"), this::onHide).size(22, 22).build();
        hideButton.setPosition(3, topMargin);
        hideButton.setTooltip(Tooltip.create(Component.literal("Hide")));
        hideButton.setTooltipDelay(14);

        pinButton = Button.builder(Component.literal("Pin"), this::onPin).size(22, 22).build();
        pinButton.setPosition(3, topMargin + 30);
        pinButton.setTooltip(Tooltip.create(Component.literal("Pin to HUD")));
        pinButton.setTooltipDelay(14);

        itemButton = Button.builder(Component.literal("Give Item"), this::onItem).size(22, 22).build();
        itemButton.setPosition(3, topMargin + 60);
        itemButton.setTooltip(Tooltip.create(Component.literal("Give Window Item")));
        itemButton.setTooltipDelay(14);

        refreshButton = Button.builder(Component.literal("\u21bb"), this::onRefresh).size(22, 22).build();
        refreshButton.setPosition(3, topMargin + 90);
        refreshButton.setTooltip(Tooltip.create(Component.literal("Refresh window list")));
        refreshButton.setTooltipDelay(14);

        for (Button b : new Button[]{grabButton, resizeButton, hideButton, pinButton, itemButton, refreshButton}) {
            buttons.add(b);
            addRenderableWidget(b);
        }
        mod.bridge.activateKeyboard();
    }

    private void onGrab(Button b) {
        if (focused != null) {
            mod.pointerGrabs.startExclusive(new WindowGrab(mod.getOrCreateDisplay(focused), 0));
            onClose();
        }
    }

    private void onHide(Button b) {
        if (focused != null) mod.displays.removeIf(d -> d.window == focused);
    }

    private void onPin(Button b) {
        if (focused != null) mod.pinnedToplevel = (mod.pinnedToplevel != focused) ? focused : null;
    }

    private void onItem(Button b) {
        if (focused != null) mod.itemManager.giveItemsIfMissing(new WFToplevel[]{focused});
    }

    private void onRefresh(Button b) {
        // 强制 native 重新枚举窗口并立即刷新列表
        mod.bridge.update();
        selector.setEntries(mod.bridge.getMappedToplevels());
    }

    private void onResize(Button b) {
        if (focused == null || focused.fullscreen) return;
        mod.bridge.sendMotionOutside();
        GLFW.glfwSetInputMode(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        resizeMode = true;
        resizeToplevel = focused;
        resizeWidth = focused.geometry.width();
        resizeHeight = focused.geometry.height();
        resizeLastX = resizeLastY = Double.NaN;
    }

    private void exitResizeMode() {
        if (resizeToplevel != null && resizeToplevel.isAlive())
            mod.bridge.resizeToplevel(resizeToplevel, resizeWidth, resizeHeight);
        long win = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(win, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        double[] mx = new double[1], my = new double[1];
        GLFW.glfwGetCursorPos(win, mx, my);
        MouseHandler mh = Minecraft.getInstance().mouseHandler;
        mh.setIgnoreFirstMove();
        resizeMode = false;
        resizeToplevel = null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics ctx, int mx, int my, float f) {
        this.renderBackground(ctx);
        ctx.renderOutline(leftMargin - 1, topMargin - 1, areaWidth + 2, areaHeight + 2, Color.white.getRGB());

        guiScale = (int) Minecraft.getInstance().getWindow().getGuiScale();
        mod.bridge.setOutputBounds(areaWidth * guiScale, areaHeight * guiScale);

        WFToplevel[] toplevels = mod.bridge.getMappedToplevels();
        selector.setEntries(toplevels);

        if (resizeMode && !resizeToplevel.isAlive()) exitResizeMode();

        WFToplevel renderToplevel;
        lastFocused = focused;

        if (!resizeMode) {
            focused = mod.bridge.getMostRecentFocus();
            if (selector.selection() == null || focused != lastFocused) selector.select(focused);
            if (selector.selection() != focused) focused = selector.selection();
            // 只在焦点真正变化时才调 focusSurface（其内部 SetForegroundWindow 会抢前台，
            // 每帧调用会导致 MC 持续失焦：按钮失效、ESC 收不到、窗口闪烁）
            if (focused != lastFocusSent) {
                mod.bridge.focusSurface(focused);
                lastFocusSent = focused;
            }
            renderToplevel = focused;
        } else {
            focused = null;
            renderToplevel = resizeToplevel;
            if (lastFocusSent != null) {
                mod.bridge.focusSurface(null);
                lastFocusSent = null;
            }
            setFocused(null);
        }

        windows.clear();
        float gs = (float) Minecraft.getInstance().getWindow().getGuiScale();
        com.mojang.blaze3d.vertex.PoseStack ps = ctx.pose();
        ps.pushPose();
        ps.scale(1 / gs, 1 / gs, 1f);

        if (renderToplevel != null) {
            prepareToplevel(renderToplevel);
            for (WindowElement el : windows) {
                WindowFramebuffer buf = el.window.framebuffer;
                if (buf == null) continue;
                RenderUtils.renderFramebuffer2D(ctx, buf,
                        (int) el.x - buf.getXOff(), (int) el.y - buf.getYOff(),
                        buf.getWidth(), buf.getHeight());
            }
        }
        ps.popPose();

        buttons.forEach(b -> b.setFocused(false));
        boolean hasFocus = focused != null;
        grabButton.active = hasFocus;
        resizeButton.active = hasFocus && !focused.fullscreen;
        hideButton.active = hasFocus && mod.hasDisplayFor(focused);
        pinButton.active = hasFocus;
        itemButton.active = hasFocus;

        boolean fullscr = hasFocus && focused.fullscreen;
        buttons.forEach(b -> b.visible = !fullscr);
        selector.visible = !fullscr;

        super.render(ctx, mx, my, f);
    }

    private HoveredSurface surfaceAt(double x, double y) {
        for (int i = windows.size() - 1; i >= 0; i--) {
            WindowElement el = windows.get(i);
            for (WFSurface s = el.window.getSurfaceTreeLast(); s != null; s = s.getPrevChild()) {
                float rx = (float) (x - el.x - s.xSubpos), ry = (float) (y - el.y - s.ySubpos);
                if (rx < 0 || ry < 0 || rx > s.width() || ry > s.height() || !s.isAlive()) continue;
                if (mod.bridge.inputRegionContains(s, rx, ry)) return new HoveredSurface(s, rx, ry);
            }
        }
        return null;
    }

    @Override
    public void mouseMoved(double x, double y) {
        Size bounds = mod.bridge.getOutputBounds();
        x *= guiScale;
        y *= guiScale;

        if (resizeMode) {
            mod.bridge.sendMotionOutside();
            if (!resizeToplevel.isAlive()) {
                exitResizeMode();
                return;
            }
            if (Double.isNaN(resizeLastX)) {
                resizeLastX = x;
                resizeLastY = y;
            }
            int dx = (int) (x - resizeLastX) / 2, dy = (int) (y - resizeLastY) / 2;
            resizeLastX = x;
            resizeLastY = y;
            resizeWidth = Mth.clamp(resizeWidth + dx, 0, bounds.width());
            resizeHeight = Mth.clamp(resizeHeight + dy, 0, bounds.height());
            mod.bridge.resizeToplevelInteractive(resizeToplevel, resizeWidth, resizeHeight);
            return;
        }

        if (implicitGrab != null && !implicitGrab.surface.isAlive()) implicitGrab = null;
        HoveredSurface h = surfaceAt(x, y);

        if (implicitGrab == null) {
            if (h != null) mod.bridge.sendMotionRefocus(h.surface(), h.rx(), h.ry());
            else mod.bridge.sendMotionOutside();
        } else {
            for (WindowElement el : windows) {
                for (WFSurface s = el.window.getSurfaceTree(); s != null && s != implicitGrab.surface; s = s.getNextChild()) {
                }
                WFSurface found = null;
                for (WFSurface s = el.window.getSurfaceTree(); s != null; s = s.getNextChild())
                    if (s == implicitGrab.surface) {
                        found = s;
                        break;
                    }
                if (found != null) {
                    mod.bridge.sendMotion((float) x - el.x - found.xSubpos, (float) y - el.y - found.ySubpos);
                    break;
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (resizeMode) return true;
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        double x = mouseX * guiScale, y = mouseY * guiScale;
        HoveredSurface h = surfaceAt(x, y);
        if (implicitGrab == null && h != null) implicitGrab = new ImplicitGrab(h.surface());
        if (implicitGrab != null && !implicitGrab.buttons.contains(button)) {
            implicitGrab.buttons.add(button);
            mod.bridge.sendButton(0x110 + button, 1);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (resizeMode) {
            exitResizeMode();
            return true;
        }
        if (super.mouseReleased(mouseX, mouseY, button)) return true;
        if (implicitGrab != null && implicitGrab.buttons.contains(button)) {
            implicitGrab.buttons.remove(button);
            mod.bridge.sendButton(0x110 + button, 0);
            if (implicitGrab.buttons.isEmpty()) implicitGrab = null;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (resizeMode) return true;
        if (getFocused() != null && getFocused().keyPressed(keyCode, scanCode, modifiers)) return true;
        if (focused != null) {
            mod.bridge.pressKey(WinFrame.correctScancode(scanCode));
            return true;
        }
        return false;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (resizeMode) return true;
        if (super.keyReleased(keyCode, scanCode, modifiers)) return true;
        if (focused != null) {
            mod.bridge.releaseKey(WinFrame.correctScancode(scanCode));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollDelta) {
        if (resizeMode) return true;
        if (super.mouseScrolled(mouseX, mouseY, scrollDelta)) return true;
        if (surfaceAt(mouseX * guiScale, mouseY * guiScale) != null) {
            mod.bridge.sendScroll(0, -(int) scrollDelta * 10);
            mod.bridge.sendScroll(1, 0);
            return true;
        }
        return false;
    }

    @Override
    public void removed() {
        if (resizeMode) exitResizeMode();
        if (implicitGrab != null) {
            implicitGrab.buttons.forEach(b -> mod.bridge.sendButton(0x110 + b, 0));
            implicitGrab = null;
        }
        mod.bridge.deactivateKeyboard();
    }

    // ── 窗口树构建 ────────────────────────────────────────────────────────────

    private void prepareToplevel(WFToplevel toplevel) {
        float x, y;
        if (!toplevel.fullscreen) {
            x = leftMargin * guiScale + Math.max(0, areaWidth * guiScale / 2f - toplevel.geometry.width() / 2f);
            y = topMargin * guiScale + Math.max(0, areaHeight * guiScale / 2f - toplevel.geometry.height() / 2f);
        } else {
            x = 0;
            y = 0;
        }
        x -= toplevel.geometry.x();
        y -= toplevel.geometry.y();
        windows.add(new WindowElement(toplevel, x, y));
        buildPopupTree(toplevel, x, y);
    }

    private void buildPopupTree(WFAbstractWindow parent, float x, float y) {
        for (WFPopup popup : mod.bridge.getMappedPopups()) {
            WFAbstractWindow root = popup;
            while (root instanceof WFPopup p) root = p.getParent();
            if (root != parent && popup.getParent() != parent) continue;
            if (popup.getParent() != parent) continue;
            float px = x + parent.geometry.x() + popup.offsetX - popup.geometry.x();
            float py = y + parent.geometry.y() + popup.offsetY - popup.geometry.y();
            windows.add(new WindowElement(popup, px, py));
            buildPopupTree(popup, px, py);
        }
    }

    // ── 内部类型 ─────────────────────────────────────────────────────────────

    public static class WindowElement {
        public final WFAbstractWindow window;
        public final float x, y;

        public WindowElement(WFAbstractWindow w, float x, float y) {
            window = w;
            this.x = x;
            this.y = y;
        }
    }

    private record HoveredSurface(WFSurface surface, float rx, float ry) {
    }

    private static class ImplicitGrab {
        final WFSurface surface;
        final HashSet<Integer> buttons = new HashSet<>();

        ImplicitGrab(WFSurface s) {
            surface = s;
        }
    }
}