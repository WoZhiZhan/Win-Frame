package com.wzz.winframe.mixin;

import com.wzz.winframe.util.ResourceUtil;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.wzz.winframe.CursorShape;
import com.wzz.winframe.WinFrame;
import com.wzz.winframe.util.GuiCompat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.20.1 移植：根据远程窗口光标形状替换准星。
 *
 * 原版（26.1.x）用 @Redirect 拦截 extractCrosshair 里的 blitSprite。1.20.1 准星绘制方法为
 * renderCrosshair(GuiGraphics)，用 blit(GUI_ICONS_LOCATION,...) 而非 sprite。这里改为
 * @Inject HEAD：当光标形状非默认时，绘制自定义光标贴图并取消原版准星。
 *
 * 自定义光标贴图为独立 PNG（assets/winframe/textures/crosshair/*.png），整张绘制。
 */
@Mixin(Gui.class)
public class GuiMixin {

    private static final String NS = WinFrame.MOD_ID;
    private static ResourceLocation cur(String p) {
        return ResourceUtil.createInstance(NS, "textures/crosshair/" + p + ".png");
    }
    private static final ResourceLocation TLBR  = cur("tlbr_diagonal");
    private static final ResourceLocation TRBL  = cur("trbl_diagonal");
    private static final ResourceLocation LR    = cur("left_right");
    private static final ResourceLocation TB    = cur("top_bottom");
    private static final ResourceLocation HELP  = cur("help");
    private static final ResourceLocation MOVE  = cur("move");
    private static final ResourceLocation PTR   = cur("pointer");
    private static final ResourceLocation TEXT  = cur("text");
    private static final ResourceLocation VTEXT = cur("vtext");
    private static final ResourceLocation WAIT  = cur("wait");
    private static final ResourceLocation ZIN   = cur("zoom_in");
    private static final ResourceLocation ZOUT  = cur("zoom_out");

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void winframe$replaceCrosshair(GuiGraphics gui, CallbackInfo ci) {
        if (WinFrame.instance == null) return;
        ResourceLocation target = forCursor(WinFrame.instance.cursorShape);
        if (target == null) return; // DEFAULT / HIDE / 无窗口交互：保留原版准星（或不画）

        Minecraft mc = Minecraft.getInstance();
        int size = 16;
        int x = (mc.getWindow().getGuiScaledWidth() - size) / 2;
        int y = (mc.getWindow().getGuiScaledHeight() - size) / 2;
        GuiCompat.blitUV(gui, target, x, y, x + size, y + size, 0f, 1f, 0f, 1f);
        ci.cancel();
    }

    private @Nullable ResourceLocation forCursor(@Nullable CursorShape c) {
        if (c == null) return null;
        return switch (c) {
            case HIDE, DEFAULT -> null;
            case HELP          -> HELP;
            case POINTER       -> PTR;
            case WAIT          -> WAIT;
            case TEXT          -> TEXT;
            case VERTICAL_TEXT -> VTEXT;
            case E_RESIZE, W_RESIZE, EW_RESIZE, COL_RESIZE -> LR;
            case N_RESIZE, S_RESIZE, NS_RESIZE, ROW_RESIZE  -> TB;
            case NE_RESIZE, SW_RESIZE, NESW_RESIZE          -> TRBL;
            case NW_RESIZE, SE_RESIZE, NWSE_RESIZE          -> TLBR;
            case ZOOM_IN   -> ZIN;
            case ZOOM_OUT  -> ZOUT;
            case ALL_RESIZE -> MOVE;
        };
    }
}
