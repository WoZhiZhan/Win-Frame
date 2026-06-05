package com.wzz.winframe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.item.WindowItem;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * 1.20.1 移植：主手持 WindowItem 时，将手部/物品渲染替换为窗口画面。
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {

    @Inject(method = "renderArmWithItem",
            at = @At("HEAD"),
            cancellable = true)
    private void winframe$renderWindowInHand(AbstractClientPlayer player, float partialTick, float yaw,
                                             InteractionHand hand, float attack, ItemStack stack,
                                             float handHeight, PoseStack poseStack, MultiBufferSource buffers,
                                             int light, CallbackInfo ci) {
        if (WinFrame.instance == null) return;
        if (!stack.is(WindowItem.WINDOW.get())) return;
        if (WindowItem.getToplevel(stack) == null) return;
        ci.cancel();

        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();

        WinFrame.instance.windowInHandRenderer.render(poseStack, buffers, attack, handHeight, light, arm, stack);
    }
}