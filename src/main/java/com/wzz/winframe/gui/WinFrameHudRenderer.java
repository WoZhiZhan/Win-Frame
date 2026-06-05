package com.wzz.winframe.gui;

import java.awt.Color;
import java.util.Calendar;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.WinFrame.KeyboardCaptureMode;
import com.wzz.winframe.bridge.WFAbstractWindow.SurfaceGeometry;
import com.wzz.winframe.bridge.WFToplevel;
import com.wzz.winframe.desktop.DesktopEntry;
import com.wzz.winframe.render.RenderUtils;
import com.wzz.winframe.render.WindowFramebuffer;
import com.wzz.winframe.util.GuiCompat;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * 1.20.1 移植：HUD 叠加渲染（时间日期、窗口列表、钉住窗口缩略图）。
 * GuiGraphicsExtractor -> GuiGraphics；Matrix3x2fStack -> PoseStack；
 * DeltaTracker 移除（1.20.1 RenderGuiEvent 用 partialTick）。
 */
public class WinFrameHudRenderer {

    private final WinFrame mod;

    public WinFrameHudRenderer(WinFrame mod) {
        this.mod = mod;
    }

    public void register() {
        MinecraftForge.EVENT_BUS.addListener(this::onRenderGui);
    }

    private void onRenderGui(RenderGuiEvent.Post event) {
        if (mod.bridge == null) return;
        GuiGraphics ctx = event.getGuiGraphics();
        renderTimeDate(ctx);
        renderAppList(ctx);
        renderPinnedToplevel(ctx);
    }

    // ── 时间日期（右上角）────────────────────────────────────────────────────
    private void renderTimeDate(GuiGraphics ctx) {
        Font font = Minecraft.getInstance().font;
        String dt = String.format("%1$tF %1$tR", Calendar.getInstance());
        GuiCompat.text(ctx, font, dt, ctx.guiWidth() - font.width(dt) - 2, 2, Color.white.getRGB(), true);
    }

    // ── 应用列表（右侧）──────────────────────────────────────────────────────
    private void renderAppList(GuiGraphics ctx) {
        if (mod.bridge == null) return;
        Font font = Minecraft.getInstance().font;
        int yoff = 30, ystep = font.lineHeight + 2;

        if (mod.keyboardCaptureMode == KeyboardCaptureMode.CAPTURE) {
            String text = "KEYBOARD CAPTURED [ESC]";
            GuiCompat.text(ctx, font, text, ctx.guiWidth() - font.width(text) - 10, yoff, Color.red.getRGB(), true);
            yoff += ystep;
        } else if (mod.keyboardCaptureMode == KeyboardCaptureMode.HARD_CAPTURE) {
            String text = "KEYBOARD CAPTURED [ALT+Q]";
            GuiCompat.text(ctx, font, text, ctx.guiWidth() - font.width(text) - 10, yoff, Color.red.getRGB(), true);
            yoff += ystep;
        }

        for (WFToplevel toplevel : mod.bridge.getMappedToplevels()) {
            String appID = toplevel.appID;
            DesktopEntry entry = mod.desktopManager != null
                    ? mod.desktopManager.getEntries().stream()
                        .filter(e -> e.appId != null && e.appId.equalsIgnoreCase(appID))
                        .findFirst().orElse(null)
                    : null;

            String name = "<unknown>";
            if (appID != null) name = appID;
            if (entry != null && entry.name != null) name = entry.name;

            Color color = mod.hasDisplayFor(toplevel) ? Color.white : Color.lightGray;
            boolean focused = toplevel == mod.bridge.getMostRecentFocus();
            String display = focused ? "\u00a7n" + name : name;

            int x = ctx.guiWidth() - font.width(name) - 10;
            GuiCompat.text(ctx, font, display, x, yoff, color.getRGB(), true);

            if (entry != null && entry.getIcon() != null) {
                ResourceLocation icon = entry.getIcon();
                int iconSize = font.lineHeight;
                GuiCompat.blitUV(ctx, icon, x - iconSize - 2, yoff, x - 2, yoff + iconSize, 0f, 1f, 0f, 1f);
            }
            yoff += ystep;
        }
    }

    // ── 钉住的顶层窗口（左上角缩略图）───────────────────────────────────────
    private void renderPinnedToplevel(GuiGraphics ctx) {
        if (mod.pinnedToplevel != null && !mod.pinnedToplevel.isAlive()) mod.pinnedToplevel = null;
        if (mod.pinnedToplevel == null) return;

        WindowFramebuffer buf = mod.pinnedToplevel.framebuffer;
        if (buf == null || !buf.isValid()) return;

        int guiScale = (int) Minecraft.getInstance().getWindow().getGuiScale();
        SurfaceGeometry geo = mod.pinnedToplevel.geometry;

        int x = -buf.getXOff() - geo.x();
        int y = -buf.getYOff() - geo.y();

        PoseStack stack = ctx.pose();
        stack.pushPose();
        stack.scale(1.0f / guiScale * 0.5f, 1.0f / guiScale * 0.5f, 1.0f);
        RenderUtils.renderFramebuffer2D(ctx, buf, x, y, buf.getWidth(), buf.getHeight());
        stack.popPose();
    }
}
