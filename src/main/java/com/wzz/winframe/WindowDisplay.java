package com.wzz.winframe;

import com.wzz.winframe.render.RenderUtils;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Vector3d;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wzz.winframe.bridge.WFAbstractWindow;
import com.wzz.winframe.bridge.WFSurface;
import com.wzz.winframe.render.WindowFramebuffer;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

public class WindowDisplay {

    public final WFAbstractWindow window;

    /** 窗口在世界中的中心点（pivot）。 */
    public Vec3 pivot = new Vec3(0, 0, 0);

    /** 窗口法向量（面朝方向）。 */
    private Vec3 normal = new Vec3(0, 0, 1);

    /** 向下向量，与 normal 正交且归一化。 */
    private Vec3 down = new Vec3(0, -1, 0);

    public double anchorDistance = 2.0;

    private int width;
    private int height;

    public WindowDisplay(WFAbstractWindow window) {
        this.window = window;
        updateGeometry();
    }

    // ── 状态查询 ──────────────────────────────────────────────────────────────

    public boolean isValid() {
        return window.isAlive() && window.framebuffer != null && window.framebuffer.isValid();
    }

    public Vec3 normal() { return normal; }
    public Vec3 down()   { return down;   }
    public Vec3 right()  { return normal.cross(down); }

    public float pixelScale() {
        if (WinFrame.instance == null || WinFrame.instance.settings == null) return 1f / 200f;
        return 1.0f / WinFrame.instance.settings.getPixelsPerBlock();
    }

    public Vec3 localX() { return right().scale(pixelScale()); }
    public Vec3 localY() { return down.scale(pixelScale());    }

    /** 根 surface 坐标系原点的世界坐标。 */
    public Vec3 origin() {
        return pivot.add(localX().scale(-width / 2.0)).add(localY().scale(-height / 2.0));
    }

    public Vec3 localToWorld(double x, double y, double z) {
        return origin().add(localX().scale(x)).add(localY().scale(y)).add(normal.scale(z));
    }

    public void moveOrigin(Vec3 pos) {
        pivot = pos.add(localX().scale(width / 2.0)).add(localY().scale(height / 2.0));
    }

    // ── 几何更新 ─────────────────────────────────────────────────────────────

    public void updateGeometry() {
        width  = window.geometry.width();
        height = window.geometry.height();
    }

    public void rotate(Vec3 normal, Vec3 down) {
        this.normal = normal;
        this.down   = down;
    }

    // ── 渲染 ─────────────────────────────────────────────────────────────────

    public void render(RenderLevelStageEvent event) {
        if (window.framebuffer == null) return;
        updateGeometry();

        int xoff = window.framebuffer.getXOff();
        int yoff = window.framebuffer.getYOff();
        int bw   = window.framebuffer.getWidth();
        int bh   = window.framebuffer.getHeight();

        Vec3 lx = localX(), ly = localY();
        Vec3 camPos = event.getCamera().getPosition();
        Vec3 originRel = origin().subtract(camPos);

        Vec3 bufOffset = lx.scale(-xoff).add(ly.scale(-yoff));
        Vec3 tl = bufOffset;
        Vec3 bl = bufOffset.add(ly.scale(bh));
        Vec3 br = bl.add(lx.scale(bw));
        Vec3 tr = tl.add(lx.scale(bw));

        PoseStack ps = event.getPoseStack();
        // 世界渲染阶段：使用 Minecraft 的主缓冲源（替代原版 26.x 的 ctx.submitNodeCollector()）
        MultiBufferSource.BufferSource bufferSource =
            Minecraft.getInstance().renderBuffers().bufferSource();
        ps.pushPose();
        ps.translate(originRel.x, originRel.y, originRel.z);
        RenderUtils.renderFramebuffer(window.framebuffer, ps, bufferSource, true, tl, bl, br, tr);
        ps.popPose();
        // 立即刷新该 RenderType 的几何，确保在当前阶段绘制出来
        bufferSource.endBatch();
    }

    // ── 世界 ↔ 表面坐标变换 ──────────────────────────────────────────────────

    public Vec3 worldToLocal(Vec3 in) {
        Vec3 lx = localX(), ly = localY();
        Vec3 rel = in.subtract(origin());
        Matrix3d mat = new Matrix3d(
            lx.x, lx.y, lx.z,
            ly.x, ly.y, ly.z,
            normal.x, normal.y, normal.z
        );
        mat.invert();
        Vector3d res = mat.transform(new Vector3d(rel.x, rel.y, rel.z));
        return new Vec3(res.x, res.y, res.z);
    }

    // ── 光线相交 ─────────────────────────────────────────────────────────────

    @Nullable
    public DisplayHitResult intersect(Vec3 pos, Vec3 dir) {
        double p1 = pivot.subtract(pos).dot(normal);
        double p2 = dir.dot(normal);
        if (p2 == 0) return null;

        double t = p1 / p2;
        if (t < 0) return null;

        Vec3 hitPos = pos.add(dir.scale(t));
        Vec3 local  = worldToLocal(hitPos);

        WFSurface hitSurface = null;
        Vec3 localRel = null;

        for (WFSurface s = window.getSurfaceTreeLast(); s != null; s = s.getPrevChild()) {
            Vec3 rel = local.subtract(s.xSubpos, s.ySubpos, 0);
            if (rel.x < 0 || rel.y < 0 || rel.x > s.width() || rel.y > s.height()) continue;
            if (WinFrame.instance != null && WinFrame.instance.bridge != null &&
                WinFrame.instance.bridge.inputRegionContains(s, rel.x, rel.y)) {
                hitSurface = s;
                localRel   = rel;
                break;
            }
        }

        double dist = (p2 > 0) ? -t : t;
        return new DisplayHitResult(this, hitSurface, hitPos, local, localRel, dist);
    }

    // ── 锚定 ─────────────────────────────────────────────────────────────────

    public void adjustAnchorDistance(double delta) {
        anchorDistance = Mth.clamp(anchorDistance + delta * 0.1, 0.5, 20.0);
    }

    public void anchorToPosView(Vec3 pos, Vec3 look, Vec3 up) {
        pivot = pos.add(look.scale(anchorDistance));
        rotate(look.reverse(), up.reverse());
    }

    public void anchorToCamera(Camera camera) {
        anchorToPosView(camera.getPosition(),
                        new Vec3(camera.getLookVector()),
                        new Vec3(camera.getUpVector()));
    }

    // ── 命中结果 ─────────────────────────────────────────────────────────────

    public static class DisplayHitResult {

        public final WindowDisplay target;
        public final @Nullable WFSurface surface;
        public final Vec3 position;
        public final Vec3 surfaceLocalOrigin;
        public final @Nullable Vec3 surfaceLocalRelative;
        public final double dist;

        public DisplayHitResult(WindowDisplay target, WFSurface surface,
                                Vec3 position, Vec3 surfaceLocalOrigin,
                                Vec3 surfaceLocalRelative, double dist) {
            this.target               = target;
            this.surface              = surface;
            this.position             = position;
            this.surfaceLocalOrigin   = surfaceLocalOrigin;
            this.surfaceLocalRelative = surfaceLocalRelative;
            this.dist                 = dist;
        }

        public boolean isMiss() { return surface == null; }

        @Override
        public String toString() {
            return "{target=" + target + ", surface=" + surface
                    + ", dist=" + dist + ", rel=" + surfaceLocalRelative + "}";
        }
    }
}
