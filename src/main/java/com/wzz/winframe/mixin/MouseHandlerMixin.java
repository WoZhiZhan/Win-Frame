package com.wzz.winframe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.wzz.winframe.WinFrame;

import net.minecraft.client.MouseHandler;

/**
 * 1.20.1 移植：
 *   - 鼠标按钮处理方法在 1.20.1 名为 onPress(long, int button, int action, int mods)，
 *     而非原版/中间版的 onButton(MouseButtonInfo)。
 *   - turnPlayer() 在 1.20.1 无参（原版/中间版为 turnPlayer(double)）。
 *   - accumulatedDX/DY 在 1.20.1 是 private（@Shadow 需匹配）。
 * 注入点统一用 HEAD，拦截判断交给 WinFrame（其内部据 grab/capture 状态决定是否消费）。
 */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {

    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void winframe$onPress(long window, int button, int action, int mods, CallbackInfo ci) {
        if (WinFrame.instance != null
                && WinFrame.instance.onButtonPress(window, button, action, mods)) {
            ci.cancel();
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void winframe$onScroll(long window, double scrollX, double scrollY, CallbackInfo ci) {
        if (WinFrame.instance != null
                && WinFrame.instance.onScroll(window, scrollX, scrollY)) {
            ci.cancel();
        }
    }

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void winframe$onTurnPlayer(CallbackInfo ci) {
        if (WinFrame.instance == null) return;
        // 键盘模式 = 鼠标交给游戏：MC 永不用鼠标转视角。
        // 但拖拽转视角时，需要把这帧的相对位移先转发给游戏（onMouseTurn 内部判断是否在拖拽）。
        if (WinFrame.instance.keyboardCaptureMode != WinFrame.KeyboardCaptureMode.NONE) {
            WinFrame.instance.onMouseTurn(accumulatedDX, accumulatedDY);
            accumulatedDX = 0;
            accumulatedDY = 0;
            ci.cancel();
        }
    }
}