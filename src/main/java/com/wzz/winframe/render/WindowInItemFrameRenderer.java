package com.wzz.winframe.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wzz.winframe.bridge.WFToplevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

public class WindowInItemFrameRenderer {

    public void render(WFToplevel toplevel, PoseStack ps, MultiBufferSource buf) {
        if (toplevel.framebuffer == null) return;

        ps.pushPose();
        ps.translate(1f, 1f, -0.01f);
        ps.scale(2f, 2f, 1f);
        ps.rotateAround(Axis.ZP.rotationDegrees(180), 0, 0, 0);

        int w = toplevel.geometry.width(), h = toplevel.geometry.height();
        int res = Math.max(w, h);
        float scale = 1f / res;
        ps.scale(scale, scale, 1f);

        int x = -toplevel.framebuffer.getXOff() - toplevel.geometry.x() + res / 2 - w / 2;
        int y = -toplevel.framebuffer.getYOff() - toplevel.geometry.y() + res / 2 - h / 2;
        int bw = toplevel.framebuffer.getWidth(), bh = toplevel.framebuffer.getHeight();

        RenderUtils.renderFramebuffer(toplevel.framebuffer, ps, buf, true,
            new Vec3(x, y, 0), new Vec3(x, y+bh, 0),
            new Vec3(x+bw, y+bh, 0), new Vec3(x+bw, y, 0));

        ps.popPose();
    }
}
