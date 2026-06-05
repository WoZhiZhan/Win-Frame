package com.wzz.winframe.render;

import java.util.ArrayList;

import com.wzz.winframe.util.ResourceUtil;
import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.bridge.WFSurface;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import org.joml.Matrix4f;

/**
 * 1.20.1 移植：把 Wayland surface 树离屏合成到一张纹理。
 *
 * 原版（26.1.x）用 RenderPipeline + RenderPass + GpuBuffer + DynamicUniformStorage 这套
 * 新 GPU 管线。1.20.1 没有这些，改用经典做法：
 *   - 离屏目标：TextureTarget（FBO）
 *   - 投影：手写正交矩阵（0..w/0..h -> NDC）
 *   - 绘制：即时模式 Tesselator + POSITION_TEX + positionTex shader
 *   - 混合：预乘 alpha (ONE, ONE_MINUS_SRC_ALPHA)
 *   - 输出：把 FBO 的颜色纹理 id 包成 AbstractTexture，注册给 TextureManager
 *
 * BufferTexture.id 是底层 GL 纹理句柄，可直接 bindTexture。
 */
public class WindowFramebuffer {

    public final WFSurface surfaceTree;
    private RenderTarget       target   = null;
    private FramebufferTexture texture  = null;
    private ResourceLocation   location = null;

    private int width  = 0;
    private int height = 0;
    private int xoff;
    private int yoff;

    public WindowFramebuffer(WFSurface surfaceTree) {
        this.surfaceTree = surfaceTree;
    }

    /** 原版用于结束 uniform 帧；1.20.1 即时模式无需此操作，保留空实现以兼容调用点。 */
    public static void endFrame() {}

    // ── 帧缓冲尺寸更新 ────────────────────────────────────────────────────────

    private void updateTarget() {
        int minX = 0, minY = 0, maxX = 0, maxY = 0;
        boolean hasValidSurface = false;

        for (WFSurface s = surfaceTree; s != null; s = s.getNextChild()) {
            if (s.width() <= 0 || s.height() <= 0) continue; // 跳过无效 surface

            hasValidSurface = true;
            int sMinX = s.xSubpos, sMinY = s.ySubpos;
            int sMaxX = sMinX + s.width(), sMaxY = sMinY + s.height();
            if (sMinX < minX) minX = sMinX;
            if (sMinY < minY) minY = sMinY;
            if (sMaxX > maxX) maxX = sMaxX;
            if (sMaxY > maxY) maxY = sMaxY;
        }

        if (!hasValidSurface) {
            destroy();
            return;
        }

        // 用局部变量计算新尺寸，避免 destroy() 的字段重置副作用污染 TextureTarget 构造
        int newXoff = -minX;
        int newYoff = -minY;
        int newW = maxX - minX;
        int newH = maxY - minY;

        // 尺寸非法或越界：销毁并退出（TextureTarget 要求 0 < size <= maxSupportedTextureSize）
        int maxSize = com.mojang.blaze3d.systems.RenderSystem.maxSupportedTextureSize();
        if (newW <= 0 || newH <= 0 || newW > maxSize || newH > maxSize) {
            destroy();
            return;
        }

        // 尺寸变化时先销毁旧 target（destroy 会把 width/height 清零，故随后立即用局部变量重设）
        boolean sizeChanged = (newW != width || newH != height);
        if (sizeChanged) destroy();

        // 提交新尺寸到字段
        xoff   = newXoff;
        yoff   = newYoff;
        width  = newW;
        height = newH;

        if (target == null) {
            try {
                target = new TextureTarget(width, height, false, Minecraft.ON_OSX);
                target.setClearColor(0f, 0f, 0f, 0f);
            } catch (IllegalArgumentException e) {
                WinFrame.LOGGER.error("Failed to create TextureTarget: {}x{}", width, height, e);
                destroy();
                return;
            }
        }
        if (texture == null) registerTexture();
    }

    // ── 渲染 ─────────────────────────────────────────────────────────────────

    public void render() {
        if (surfaceTree == null) return;
        updateTarget();
        if (target == null) return;

        // 收集待绘制 surface
        ArrayList<SurfaceDraw> draws = new ArrayList<>();
        for (WFSurface s = surfaceTree; s != null; s = s.getNextChild()) {
            SurfaceDraw d = bakeSurface(s, xoff + s.xSubpos, yoff + s.ySubpos);
            if (d != null) draws.add(d);
        }

        // 绑定离屏 FBO，清空为透明
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);

        // 保存并设置投影：把 (0..width, 0..height) 映射到 NDC，并翻转 Y（FBO 原点左下）
        Matrix4f ortho = new Matrix4f().setOrtho(0.0f, width, height, 0.0f, -1000.0f, 1000.0f);
        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        var prevSort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(ortho, com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);

        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.setIdentity();
        RenderSystem.applyModelViewMatrix();

        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        // 预乘 alpha：源色已乘过 alpha
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);

        for (SurfaceDraw d : draws) {
            RenderSystem.setShaderTexture(0, d.glTextureId);
            // 纹理过滤：最近邻（与原版 FilterMode.NEAREST 一致）
            GlStateManager._bindTexture(d.glTextureId);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);

            Tesselator tess = Tesselator.getInstance();
            BufferBuilder bb = tess.getBuilder();
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            // V 坐标翻转（v2<->v1）：抵消离屏 FBO 作为纹理时的 Y 轴翻转，使窗口画面正立
            bb.vertex(d.x,       d.y,       0).uv(d.u1, d.v2).endVertex();
            bb.vertex(d.x,       d.y + d.h, 0).uv(d.u1, d.v1).endVertex();
            bb.vertex(d.x + d.w, d.y + d.h, 0).uv(d.u2, d.v1).endVertex();
            bb.vertex(d.x + d.w, d.y,       0).uv(d.u2, d.v2).endVertex();
            tess.end();
        }

        // 还原状态（关键：恢复默认 blend func，否则残留的预乘 blend 会让后续 GUI/标题界面变亮）
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        modelView.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(prevProj, prevSort);

        target.unbindWrite();
        // 还原回主帧缓冲
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    private SurfaceDraw bakeSurface(WFSurface surface, float x, float y) {
        BufferTexture buf = surface.getBuffer();
        if (buf == null) return null;

        float w = surface.width();
        float h = surface.height();

        float u1 = 0f, v1 = 0f, u2 = 1f, v2 = 1f;
        WFSurface.ViewportSource src = surface.getViewportSource();
        if (src != null) {
            u1 = (float) (src.x / buf.width);
            v1 = (float) (src.y / buf.height);
            u2 = (float) ((src.x + src.width) / buf.width);
            v2 = (float) ((src.y + src.height) / buf.height);
        }

        return new SurfaceDraw(buf.id, x, y, w, h, u1, v1, u2, v2);
    }

    // ── 纹理注册：把 FBO 颜色附件包成 AbstractTexture ──────────────────────────

    private void registerTexture() {
        if (target == null) return;
        location = ResourceUtil.createInstance(WinFrame.MOD_ID,
                "fb/" + Integer.toHexString(this.hashCode()) + "_" + Integer.toHexString(surfaceTree.hashCode()));
        texture = new FramebufferTexture(target.getColorTextureId());
        Minecraft.getInstance().getTextureManager().register(location, texture);
    }

    private void unregisterTexture() {
        if (location != null) {
            Minecraft.getInstance().getTextureManager().release(location);
            location = null;
        }
        texture = null;
    }

    public void destroy() {
        unregisterTexture();
        if (target != null) { target.destroyBuffers(); target = null; }
        width = 0; height = 0;
    }

    // ── 公开访问 ─────────────────────────────────────────────────────────────

    public int getWidth()  { return width;  }
    public int getHeight() { return height; }
    public int getXOff()   { return xoff;   }
    public int getYOff()   { return yoff;   }
    public boolean isValid()                     { return target != null; }
    public ResourceLocation getTextureLocation() { return location; }
    public int getColorTextureId() { return target != null ? target.getColorTextureId() : 0; }

    // ── 内部类型 ─────────────────────────────────────────────────────────────

    private record SurfaceDraw(int glTextureId, float x, float y, float w, float h,
                               float u1, float v1, float u2, float v2) {}

    /**
     * 把一个已存在的 GL 纹理 id 包装成 AbstractTexture，使其能被 TextureManager 管理、
     * 被 RenderType / shader 当作普通贴图引用。FBO 自身负责该纹理的生命周期，
     * 故这里 load 为空、不在 close 时删除纹理。
     */
    private static class FramebufferTexture extends AbstractTexture {
        FramebufferTexture(int glId) {
            this.id = glId;
        }
        @Override public void load(ResourceManager manager) {}
        // FBO 的 destroyBuffers() 负责删除该 colorTexture，故此处不再删除，避免双删野指针。
        @Override public void releaseId() { this.id = -1; }
        @Override public void close() {}
    }
}