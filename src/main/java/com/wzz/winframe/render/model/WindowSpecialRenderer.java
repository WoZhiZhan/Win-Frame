package com.wzz.winframe.render.model;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.bridge.WFToplevel;
import com.wzz.winframe.desktop.DesktopEntry;
import com.wzz.winframe.item.WindowItem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 1.20.1 移植：window item 在背包 / 掉落 / 物品框中的外观——渲染对应 app 的图标四边形。
 *
 * 原版（26.1.x）用 SpecialModelRenderer + SelectItemModelProperty + SpecialModelRenderers
 * 注册体系。1.20.1 无此体系，改用 Forge 的 BlockEntityWithoutLevelRenderer (BEWLR)，
 * 通过 WindowItem.initializeClient 注册。WindowStateProperty 的三态判断逻辑内联于此。
 *
 * 注意：这里渲染的是「物品图标」，与窗口实时画面（由 ItemFrame/InHand Mixin 渲染）是两条路。
 */
public class WindowSpecialRenderer extends BlockEntityWithoutLevelRenderer {

    public WindowSpecialRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),
              Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps,
                             MultiBufferSource buffers, int light, int overlay) {
        ResourceLocation icon = resolveIcon(stack);
        if (icon == null) {
            // 没有 app 图标时，回退渲染窗口实时画面（framebuffer），避免手持/物品栏空白
            renderWindowFramebuffer(stack, ps, buffers, light);
            return;
        }

        RenderType type = RenderType.entityTranslucent(icon);
        VertexConsumer buf = buffers.getBuffer(type);
        Pose pose = ps.last();

        // 正面 + 背面四边形（单位正方形 0..1）
        emit(buf, pose, light, overlay, +1f, false);
        emit(buf, pose, light, overlay, -1f, true);
    }

    private static void emit(VertexConsumer buf, Pose pose, int light, int overlay, float nz, boolean reverse) {
        // 角点 (x,y)，z=0
        float[][] corners = {{0,1},{0,0},{1,0},{1,1}};
        float[][] uvs     = {{0,0},{0,1},{1,1},{1,0}};
        int[] order = reverse ? new int[]{0,3,2,1} : new int[]{0,1,2,3};
        Matrix4f mat = pose.pose();
        for (int i : order) {
            buf.vertex(mat, corners[i][0], corners[i][1], 0f)
               .color(255, 255, 255, 255)
               .uv(uvs[i][0], uvs[i][1])
               .overlayCoords(overlay)
               .uv2(light)
               .normal(pose.normal(), 0f, 0f, nz)
               .endVertex();
        }
    }

    /** 回退：直接渲染窗口 framebuffer 纹理到物品四边形（手持/物品栏可见实时画面）。 */
    private static void renderWindowFramebuffer(ItemStack stack, PoseStack ps,
                                                MultiBufferSource buffers, int light) {
        WFToplevel t = WindowItem.getToplevel(stack);
        if (t == null || t.framebuffer == null || !t.framebuffer.isValid()) return;
        ResourceLocation tex = t.framebuffer.getTextureLocation();
        if (tex == null) return;

        RenderType type = RenderType.entityTranslucent(tex);
        VertexConsumer buf = buffers.getBuffer(type);
        Pose pose = ps.last();
        emit(buf, pose, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, +1f, false);
        emit(buf, pose, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, -1f, true);
    }

    /** 取 app 图标；对应原 WindowStateProperty 的 NONE/ICON/BROKEN 判定。 */
    private static ResourceLocation resolveIcon(ItemStack stack) {
        WFToplevel t = WindowItem.getToplevel(stack);
        if (t == null) return null;                               // BROKEN
        if (WinFrame.instance == null || WinFrame.instance.desktopManager == null) return null; // NONE
        DesktopEntry entry = WinFrame.instance.desktopManager.getEntries().stream()
            .filter(e -> e.appId != null && e.appId.equalsIgnoreCase(t.appID))
            .findFirst().orElse(null);
        return entry != null ? entry.getIcon() : null;            // ICON or NONE
    }
}