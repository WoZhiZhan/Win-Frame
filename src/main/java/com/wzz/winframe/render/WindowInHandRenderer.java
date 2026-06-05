package com.wzz.winframe.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wzz.winframe.WinFrame;
import com.wzz.winframe.bridge.WFToplevel;
import com.wzz.winframe.bridge.WinFrameBridge.Size;
import com.wzz.winframe.item.WindowItem;
import com.wzz.winframe.mixin.IItemInHandRendererMixin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class WindowInHandRenderer {

    public void render(PoseStack ps, MultiBufferSource buf, float attack, float handHeight,
                       int light, HumanoidArm arm, ItemStack stack) {
        ps.pushPose();
        float h = arm == HumanoidArm.RIGHT ? 1f : -1f;
        ps.translate(h * 0.125f, -0.125f, 0f);

        if (!Minecraft.getInstance().player.isInvisible()) {
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees(h * 10f));
            renderArm(ps, buf, light, handHeight, attack, arm);
            ps.popPose();
        }

        ps.translate(h * 0.8f, handHeight * -0.6f - 0.275f, -0.85f);
        float sa = Mth.sqrt(attack);
        float osci = Mth.sin(sa * (float) Math.PI);
        ps.translate(h * -0.6f * osci, 0.55f * Mth.sin(sa * (float)(Math.PI * 2)) - 0.3f * osci,
                     -0.6f * Mth.sin(attack * (float) Math.PI));
        ps.mulPose(Axis.XP.rotationDegrees(osci * -45f));
        ps.mulPose(Axis.YP.rotationDegrees(h * osci * -30f));

        renderWindow(ps, buf, h, stack);
        ps.popPose();
    }

    public void renderWindow(PoseStack ps, MultiBufferSource buf, float side, ItemStack stack) {
        WFToplevel toplevel = WindowItem.getToplevel(stack);
        if (toplevel == null || toplevel.framebuffer == null) return;

        float w = toplevel.geometry.width(), h = toplevel.geometry.height();
        Size size = WinFrame.instance.bridge.getOutputSize();
        float sw = size.width(), sh = size.height();

        float wscale, hscale;
        float relW = (w / h) / (sw / sh);
        if (relW <= 1) { wscale = (w / h) / (sw / sh); hscale = 1f / (sw / sh); }
        else           { wscale = 1f; hscale = h / w; }

        float threshold = 0.5f, moveDist = 0.14f;
        float offset = (Math.min(wscale, threshold) - threshold) * (moveDist / threshold);
        ps.translate(offset * side, 0, 0);

        float scale = 0.6f;
        ps.scale(scale, scale, 1f);
        ps.translate(-wscale / 2 * side, hscale / 2f, 0);
        ps.scale(wscale, hscale, 1f);
        ps.translate(-0.5, -0.5, 0);

        RenderUtils.renderFramebuffer(toplevel.framebuffer, ps, buf, false,
            new Vec3(0,1,0), new Vec3(0,0,0), new Vec3(1,0,0), new Vec3(1,1,0));
    }

    public void renderArm(PoseStack ps, MultiBufferSource buf, int light, float handHeight,
                          float attack, HumanoidArm arm) {
        ((IItemInHandRendererMixin) Minecraft.getInstance()
            .getEntityRenderDispatcher().getItemInHandRenderer())
            .invokeRenderPlayerArm(ps, buf, light, handHeight, attack, arm);
    }
}
