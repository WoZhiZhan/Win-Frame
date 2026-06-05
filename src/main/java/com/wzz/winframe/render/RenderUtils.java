package com.wzz.winframe.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.util.GuiCompat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 1.20.1 移植：把窗口 framebuffer 纹理渲染为 3D 世界中的四边形（物品框 / 手持）。
 *
 * 渲染管线用 WindowRenderTypes（自定义 RenderType + 自定义 shader），完整保留原版的
 * RGSS 抗锯齿与 cutout/translucent 区分。顶点格式 POSITION_TEX（与 shader 一致）。
 * 由 SubmitNodeCollector 改为 MultiBufferSource 即时几何提交。
 */
public class RenderUtils {

    public static void renderFramebuffer(WindowFramebuffer framebuffer, PoseStack poseStack,
                                          MultiBufferSource bufferSource, boolean cutout,
                                          Vec3 tl, Vec3 bl, Vec3 br, Vec3 tr) {
        if (!framebuffer.isValid()) return;
        ResourceLocation tex = framebuffer.getTextureLocation();
        if (tex == null) return;

        boolean antialias = WinFrame.instance != null
                && WinFrame.instance.settings != null
                && WinFrame.instance.settings.isWindowAntialiasing();

        RenderType type = WindowRenderTypes.get(tex, cutout, antialias);
        VertexConsumer buf = bufferSource.getBuffer(type);
        Pose pose = poseStack.last();

        // 正面 + 背面（背面顶点反向，确保从背后也可见）
        emitQuad(buf, pose, false, tl, bl, br, tr);
        emitQuad(buf, pose, true,  tl, bl, br, tr);
    }

    private static void emitQuad(VertexConsumer buf, Pose pose, boolean reverse,
                                 Vec3 tl, Vec3 bl, Vec3 br, Vec3 tr) {
        if (!reverse) {
            vert(buf, pose, tl, 0f, 0f);
            vert(buf, pose, bl, 0f, 1f);
            vert(buf, pose, br, 1f, 1f);
            vert(buf, pose, tr, 1f, 0f);
        } else {
            vert(buf, pose, tr, 1f, 0f);
            vert(buf, pose, br, 1f, 1f);
            vert(buf, pose, bl, 0f, 1f);
            vert(buf, pose, tl, 0f, 0f);
        }
    }

    /** POSITION_TEX 顶点（与窗口 shader 的属性 Position/UV0 对应）。 */
    private static void vert(VertexConsumer buf, Pose pose, Vec3 p, float u, float v) {
        Vector3f pos = p.toVector3f();
        Matrix4f mat = pose.pose();
        buf.vertex(mat, pos.x(), pos.y(), pos.z()).uv(u, v).endVertex();
    }

    /** 2D（HUD）渲染：把 framebuffer 纹理整张画到屏幕矩形。 */
    public static void renderFramebuffer2D(GuiGraphics ctx, WindowFramebuffer framebuffer,
                                            int x, int y, int w, int h) {
        if (!framebuffer.isValid()) return;
        ResourceLocation tex = framebuffer.getTextureLocation();
        if (tex == null) return;
        GuiCompat.blitUV(ctx, tex, x, y, x + w, y + h, 0f, 1f, 0f, 1f);
    }
}
