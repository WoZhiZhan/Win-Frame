package com.wzz.winframe.mixin;

import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.wzz.winframe.WinFrame;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;

/**
 * 1.20.1 移植：原版用 KeyEvent 对象（1.21）+ INVOKE InputConstants.getKey(KeyEvent) 注入点。
 * 1.20.1 keyPress(long window, int key, int scancode, int action, int modifiers) 为原始参数，
 * 且无该 INVOKE 点。改为 HEAD 注入并在 Java 内判断条件：
 *   - 全局：始终向 native 同步按键状态（internalKeyUpdate）
 *   - 游戏内（有 level、无 screen）：转发给 WinFrame.onKeyPress，捕获则 cancel
 */
@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void winframe$onKeyPress(long window, int key, int scancode, int action, int modifiers,
                                     CallbackInfo ci) {
        if (WinFrame.instance == null) return;

        int sc = WinFrame.correctScancode(scancode);

        // 全局：同步 native 按键状态
        if ((action == GLFW.GLFW_PRESS || action == GLFW.GLFW_RELEASE)
                && WinFrame.instance.bridge != null) {
            WinFrame.instance.bridge.internalKeyUpdate(sc, action == GLFW.GLFW_PRESS);
        }

        // 游戏内捕获：仅在有世界且无打开界面时
        if (Minecraft.getInstance().level == null) return;
        if (Minecraft.getInstance().screen != null) return;

        if (WinFrame.instance.onKeyPress(window, key, sc, action, modifiers)) {
            ci.cancel();
        }
    }
}
