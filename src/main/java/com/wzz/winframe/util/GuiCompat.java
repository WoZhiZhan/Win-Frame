package com.wzz.winframe.util;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

import org.joml.Matrix4f;

/**
 * 1.20.1 兼容层。
 *
 * 原项目针对 1.21.6 的 {@code GuiGraphicsExtractor} 编写，使用了几个 1.20.1
 * {@code GuiGraphics} 上不存在或语义不同的方法：
 *   - blit(rl, x1, y1, x2, y2, u0, u1, v0, v1)  —— 角坐标 + 归一化 UV
 *   - text(font, component, x, y, color)
 *   - outline(x, y, w, h, color)
 *
 * 这里用 1.20.1 的真实 API 提供等价实现。调用点把
 *   ctx.blit(...)  ->  GuiCompat.blitUV(ctx, ...)
 *   ctx.text(...)  ->  GuiCompat.text(ctx, ...)
 *   ctx.outline(...) -> ctx.renderOutline(...)
 *   ARGB.color(...) -> FastColor.ARGB32.color(...)
 */
public final class GuiCompat {
    private GuiCompat() {}

    /**
     * 把整张（或归一化 UV 区域的）贴图绘制到屏幕矩形 (x1,y1)-(x2,y2)。
     * 对应 1.21.6 的 ctx.blit(rl, x1, y1, x2, y2, u0, u1, v0, v1)。
     * 注意 1.21.6 该方法参数顺序为 (u0, u1, v0, v1)。
     */
    public static void blitUV(GuiGraphics gui, ResourceLocation tex,
                              int x1, int y1, int x2, int y2,
                              float u0, float u1, float v0, float v1) {
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        Matrix4f mat = gui.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // 顶点顺序遵循 GuiGraphics.innerBlit 的约定（左上 -> 左下 -> 右下 -> 右上）
        bb.vertex(mat, (float) x1, (float) y1, 0f).uv(u0, v0).endVertex();
        bb.vertex(mat, (float) x1, (float) y2, 0f).uv(u0, v1).endVertex();
        bb.vertex(mat, (float) x2, (float) y2, 0f).uv(u1, v1).endVertex();
        bb.vertex(mat, (float) x2, (float) y1, 0f).uv(u1, v0).endVertex();
        BufferUploader.drawWithShader(bb.end());

        RenderSystem.disableBlend();
    }

    /** 对应 1.21.6 的 ctx.text(font, component, x, y, color)（带阴影绘制）。 */
    public static void text(GuiGraphics gui, Font font, Component text, int x, int y, int color) {
        gui.drawString(font, text, x, y, color, true);
    }

    /** 颜色构造，替代 net.minecraft.util.ARGB.color(a, r, g, b)。 */
    public static int argb(int a, int r, int g, int b) {
        return FastColor.ARGB32.color(a, r, g, b);
    }

    private static int a(float alpha) { return Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f); }

    /** 替代 ARGB.black(alpha)。 */
    public static int black(float alpha) { return FastColor.ARGB32.color(a(alpha), 0, 0, 0); }

    /** 替代 ARGB.white(alpha)。 */
    public static int white(float alpha) { return FastColor.ARGB32.color(a(alpha), 255, 255, 255); }

    /** 替代 ARGB.gray(alpha)（灰度 0.5）。 */
    public static int gray(float alpha) { return FastColor.ARGB32.color(a(alpha), 128, 128, 128); }

    /** 带 active/inactive 调暗的文字绘制，替代 ctx.text(font, c, x, y, color, active)。 */
    public static void text(GuiGraphics gui, Font font, Component text, int x, int y, int color, boolean active) {
        // active=false 时降低 alpha 到约 0.4 以表现禁用态
        int c = active ? color : ((color & 0x00FFFFFF) | 0x66000000);
        gui.drawString(font, text, x, y, c, true);
    }

    /** String 版文字绘制，替代 ctx.text(font, String, x, y, color, shadow)。 */
    public static void text(GuiGraphics gui, Font font, String text, int x, int y, int color, boolean shadow) {
        gui.drawString(font, text, x, y, color, shadow);
    }
}
