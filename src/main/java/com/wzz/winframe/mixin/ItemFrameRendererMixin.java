package com.wzz.winframe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wzz.winframe.WinFrame;
import com.wzz.winframe.bridge.WFToplevel;
import com.wzz.winframe.item.WindowItem;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;

/**
 * 1.20.1 移植：原版用 render-state 体系（extractRenderState + ItemFrameRenderState）注入。
 * 1.20.1 ItemFrameRenderer.render 直接接收 ItemFrame 实体，无 render-state。
 * 这里在 render HEAD 检测画框内是否为 WindowItem：是则渲染窗口实时画面并取消原版物品渲染。
 */
@Mixin(ItemFrameRenderer.class)
public class ItemFrameRendererMixin {

    @Inject(method = "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void winframe$renderWindow(ItemFrame entity, float yaw, float partialTick,
                                       PoseStack poseStack, MultiBufferSource buffers, int light,
                                       CallbackInfo ci) {
        if (WinFrame.instance == null) return;
        ItemStack stack = entity.getItem();
        if (!stack.is(WindowItem.WINDOW.get())) return;

        WFToplevel toplevel = WindowItem.getToplevel(stack);
        if (toplevel == null || toplevel.framebuffer == null) return;

        // 渲染窗口画面到画框，并取消原版物品渲染
        WinFrame.instance.windowInItemFrameRenderer.render(toplevel, poseStack, buffers);
        ci.cancel();
    }
}
