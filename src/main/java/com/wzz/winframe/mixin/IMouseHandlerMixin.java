package com.wzz.winframe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.MouseHandler;

@Mixin(MouseHandler.class)
public interface IMouseHandlerMixin {
    @Invoker("onMove")
    void invokeOnMove(long window, double x, double y);
}
