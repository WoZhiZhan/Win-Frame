package com.wzz.winframe.render;

import java.util.function.Function;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import com.wzz.winframe.WinFrame;

import com.wzz.winframe.util.ResourceUtil;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.20.1 移植：保留原版 RGSS 抗锯齿。
 *
 * 原版（26.1.x）用 RenderPipeline + withShaderDefine("RGSS"/"ALPHA_CUTOUT") 运行时宏切换。
 * 1.20.1 ShaderInstance 不支持运行时 define，故把 #ifdef 手动展开为 4 个独立 shader：
 *   window_cutout / window_translucent / window_cutout_rgss / window_translucent_rgss
 * （见 assets/winframe/shaders/core/）。本类继承 RenderType 以访问其 protected 状态分片常量，
 * 并据 cutout × antialias 组合选择对应 shader 构造自定义 RenderType。
 */
public class WindowRenderTypes extends RenderType {

    // 占位构造（继承仅为访问 protected 成员，实例不会被使用）
    private WindowRenderTypes(String name, VertexFormat fmt, VertexFormat.Mode mode, int size,
                              boolean affectsCrumbling, boolean sortOnUpload,
                              Runnable setup, Runnable clear) {
        super(name, fmt, mode, size, affectsCrumbling, sortOnUpload, setup, clear);
    }

    // ── 4 个 ShaderInstance 持有者（由 RegisterShadersEvent 填充）────────────────
    public static ShaderInstance CUTOUT_SHADER;
    public static ShaderInstance TRANSLUCENT_SHADER;
    public static ShaderInstance CUTOUT_RGSS_SHADER;
    public static ShaderInstance TRANSLUCENT_RGSS_SHADER;

    public static final ResourceLocation SH_CUTOUT          = ResourceUtil.createInstance(WinFrame.MOD_ID, "window_cutout");
    public static final ResourceLocation SH_TRANSLUCENT     = ResourceUtil.createInstance(WinFrame.MOD_ID, "window_translucent");
    public static final ResourceLocation SH_CUTOUT_RGSS     = ResourceUtil.createInstance(WinFrame.MOD_ID, "window_cutout_rgss");
    public static final ResourceLocation SH_TRANSLUCENT_RGSS = ResourceUtil.createInstance(WinFrame.MOD_ID, "window_translucent_rgss");

    public static final VertexFormat WINDOW_FORMAT = DefaultVertexFormat.POSITION_TEX;

    private static final ShaderStateShard S_CUTOUT          = new ShaderStateShard(() -> CUTOUT_SHADER);
    private static final ShaderStateShard S_TRANSLUCENT     = new ShaderStateShard(() -> TRANSLUCENT_SHADER);
    private static final ShaderStateShard S_CUTOUT_RGSS     = new ShaderStateShard(() -> CUTOUT_RGSS_SHADER);
    private static final ShaderStateShard S_TRANSLUCENT_RGSS = new ShaderStateShard(() -> TRANSLUCENT_RGSS_SHADER);

    // 缓存：按贴图 location 生成 RenderType
    private static final Function<ResourceLocation, RenderType> CUTOUT = Util.memoize(
        tex -> build("winframe_window_cutout", tex, S_CUTOUT, false));
    private static final Function<ResourceLocation, RenderType> TRANSLUCENT = Util.memoize(
        tex -> build("winframe_window_translucent", tex, S_TRANSLUCENT, true));
    private static final Function<ResourceLocation, RenderType> CUTOUT_RGSS = Util.memoize(
        tex -> build("winframe_window_cutout_rgss", tex, S_CUTOUT_RGSS, false));
    private static final Function<ResourceLocation, RenderType> TRANSLUCENT_RGSS = Util.memoize(
        tex -> build("winframe_window_translucent_rgss", tex, S_TRANSLUCENT_RGSS, true));

    private static RenderType build(String name, ResourceLocation tex, ShaderStateShard shader, boolean translucent) {
        CompositeState state = CompositeState.builder()
            .setShaderState(shader)
            .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
            .setTransparencyState(translucent ? TRANSLUCENT_TRANSPARENCY : NO_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(NO_LIGHTMAP)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_DEPTH_WRITE)
            .createCompositeState(false);
        return create(name, WINDOW_FORMAT, VertexFormat.Mode.QUADS, 256, false, translucent, state);
    }

    /** 据 cutout × antialias 选择 RenderType。 */
    public static RenderType get(ResourceLocation tex, boolean cutout, boolean antialias) {
        if (antialias) return cutout ? CUTOUT_RGSS.apply(tex) : TRANSLUCENT_RGSS.apply(tex);
        return cutout ? CUTOUT.apply(tex) : TRANSLUCENT.apply(tex);
    }
}
