package com.wzz.winframe.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

import org.joml.Matrix4f;

/**
 * 1.20.1 移植：透明度修复。把主渲染目标的 alpha 通道整体填为 1.0，
 * 防止窗口半透明内容导致 Minecraft 画面 alpha 穿透。
 *
 * 原版（26.1.x）用自定义 RenderPipeline（screenquad + singlecolor shader，WRITE_ALPHA）
 * 经 RenderPass 绘制全屏三角。1.20.1 无此机制，改用：colorMask 仅放行 alpha 通道，
 * 即时模式画一个覆盖整屏的四边形，alpha 写 1.0。
 */
public class WindowTranslucencyHotfix {

    public static void render() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        // 主帧缓冲为当前绑定目标
        mc.getMainRenderTarget().bindWrite(false);

        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        // 仅允许写入 alpha 通道，保留 RGB 不变
        RenderSystem.colorMask(false, false, false, true);

        // 用 NDC 全屏四边形（不依赖投影矩阵），positionColor shader，alpha=255
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f id = new Matrix4f(); // identity -> 顶点已在 NDC

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder bb = tess.getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.vertex(id, -1f, -1f, 0f).color(255, 255, 255, 255).endVertex();
        bb.vertex(id,  1f, -1f, 0f).color(255, 255, 255, 255).endVertex();
        bb.vertex(id,  1f,  1f, 0f).color(255, 255, 255, 255).endVertex();
        bb.vertex(id, -1f,  1f, 0f).color(255, 255, 255, 255).endVertex();
        tess.end();

        // 还原状态
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.enableDepthTest();
    }
}
