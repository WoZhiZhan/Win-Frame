package com.wzz.winframe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.gui.WinFrameSettingsScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 1.20.1 移植：在暂停菜单加一个 WinFrame 设置按钮。
 * 原版用 SpriteIconButton + GridLayout（1.20.1 无）。改为 init TAIL 注入一个普通 Button。
 */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    protected PauseScreenMixin() { super(null); }

    @Inject(method = "init", at = @At("TAIL"))
    private void winframe$addButton(CallbackInfo ci) {
        Button btn = Button.builder(Component.literal("WinFrame"),
                b -> Minecraft.getInstance().setScreen(new WinFrameSettingsScreen(WinFrame.instance)))
            .bounds(4, 4, 100, 20)
            .build();
        this.addRenderableWidget(btn);
    }
}
