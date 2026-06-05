package com.wzz.winframe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;

/**
 * 1.20.1 移植：renderPlayerArm 在 1.20.1 用 MultiBufferSource（原版/中间版为 SubmitNodeCollector）。
 * 签名：renderPlayerArm(PoseStack, MultiBufferSource, int light, float handHeight, float attack, HumanoidArm)
 */
@Mixin(ItemInHandRenderer.class)
public interface IItemInHandRendererMixin {
    @Invoker("renderPlayerArm")
    void invokeRenderPlayerArm(PoseStack poseStack, MultiBufferSource buffers,
                               int light, float handHeight, float attack, HumanoidArm arm);
}
