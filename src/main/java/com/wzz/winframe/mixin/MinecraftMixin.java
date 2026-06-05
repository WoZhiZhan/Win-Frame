package com.wzz.winframe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.render.WindowTranslucencyHotfix;

import net.minecraft.client.Minecraft;

/**
 * 1.20.1 移植：每帧末尾驱动 WinFrame native 更新 + 透明度修复。
 * runTick 中的 setErrorSection("Post render") 注入点在 1.20.1 仍存在。
 * （准星拾取改由 GameRendererMixin 处理——1.20.1 的 pick(float) 在 GameRenderer 而非 Minecraft。）
 */
@Mixin(Minecraft.class)
public class MinecraftMixin {

    @Inject(method = "runTick",
            at = @At(value = "INVOKE_STRING",
                     target = "Lcom/mojang/blaze3d/platform/Window;setErrorSection(Ljava/lang/String;)V",
                     args = "ldc=Post render"))
    private void winframe$onPostRender(boolean doTick, CallbackInfo ci) {
        if (WinFrame.instance == null) return;
        WinFrame.instance.update();
        if (WinFrame.instance.settings != null && WinFrame.instance.settings.isTranslucencyHotfix())
            WindowTranslucencyHotfix.render();
    }
}
