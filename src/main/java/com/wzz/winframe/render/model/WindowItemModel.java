package com.wzz.winframe.render.model;

/**
 * 1.20.1 移植：原版用 SpecialModelRenderers / SelectItemModelProperties 的 ID_MAPPER 注册
 * item 特殊模型。1.20.1 无此体系，window item 的图标渲染改由 Forge BEWLR 实现
 * （见 WindowItem.initializeClient -> WindowSpecialRenderer）。
 *
 * 此类保留 register() 空方法以兼容 WinFrame 的调用点；实际注册已移至 WindowItem。
 */
public class WindowItemModel {
    public static void register() {
        // no-op：BEWLR 注册在 WindowItem.initializeClient 完成
    }
}
