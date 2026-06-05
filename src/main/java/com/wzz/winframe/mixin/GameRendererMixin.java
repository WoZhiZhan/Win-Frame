package com.wzz.winframe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.wzz.winframe.WinFrame;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 1.20.1 移植：准星拾取覆盖。原版在 Minecraft.pick(float)，但 1.20.1 的拾取逻辑在
 * GameRenderer.pick(float)。当鼠标悬停在窗口画框上时，屏蔽方块/实体选中。
 */
@Mixin(GameRenderer.class)
public class GameRendererMixin {

    @Inject(method = "pick", at = @At("TAIL"))
    private void winframe$onPick(float partialTick, CallbackInfo ci) {
        if (WinFrame.instance == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        HitResult result = mc.hitResult;
        Vec3 pos = mc.player.getEyePosition(partialTick);
        WinFrame.instance.trueGameHitResult = result;
        if (WinFrame.instance.overridePickBlock) {
            mc.hitResult = BlockHitResult.miss(pos, Direction.DOWN, BlockPos.containing(pos));
            mc.crosshairPickEntity = null;
        }
    }
}
