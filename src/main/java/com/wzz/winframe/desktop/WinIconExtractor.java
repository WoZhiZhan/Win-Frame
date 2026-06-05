package com.wzz.winframe.desktop;

import java.awt.image.BufferedImage;
import java.io.File;

import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.filechooser.FileSystemView;

import com.wzz.winframe.util.ResourceUtil;
import org.jetbrains.annotations.Nullable;

import com.wzz.winframe.WinFrame;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Windows 应用图标提取器。
 *
 * 通过 Java AWT 的 {@code FileSystemView.getSystemIcon()} 获取 .exe 的关联图标，
 * 将其转换为 Minecraft {@link DynamicTexture} 并注册，供 UI 渲染使用。
 *
 * 注意：必须在渲染线程调用（GL 上下文存在时）。
 */
public class WinIconExtractor {

    /**
     * 为给定可执行路径提取并注册图标纹理。
     * @param execPath  可执行文件绝对路径
     * @param iconId    自定义贴图 ID（通常用 appId 生成）
     * @return 注册成功返回 ResourceLocation，失败返回 null
     */
    @Nullable
    public static ResourceLocation extractAndRegister(String execPath, String iconId) {
        if (execPath == null || execPath.isBlank()) return null;

        File file = new File(execPath);
        if (!file.exists()) {
            // 如果 execPath 不是完整路径，尝试在系统 PATH 中搜索
            file = findOnPath(execPath);
            if (file == null) return null;
        }

        try {
            // AWT 必须先初始化 Toolkit（在非 EDT 线程调用时需要这一行）
            java.awt.Toolkit.getDefaultToolkit();

            Icon icon = FileSystemView.getFileSystemView().getSystemIcon(file, 32, 32);
            if (icon == null) return null;

            // 将 Swing Icon 渲染到 BufferedImage（ARGB）
            BufferedImage img = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(),
                                                  BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = img.createGraphics();
            icon.paintIcon(null, g, 0, 0);
            g.dispose();

            return registerTexture(img, iconId);

        } catch (Exception e) {
            WinFrame.LOGGER.warn("[WinFrame] Failed to extract icon for {}: {}", execPath, e.getMessage());
            return null;
        }
    }

    /** 将 BufferedImage 上传为 GL 纹理并注册到 TextureManager。 */
    private static ResourceLocation registerTexture(BufferedImage img, String iconId) {
        int w = img.getWidth(), h = img.getHeight();

        // NativeImage 内部像素格式为 ABGR(0xAABBGGRR)，而 BufferedImage.getRGB 返回 ARGB(0xAARRGGBB)，
        // 需做 R<->B 通道交换，否则图标红蓝颠倒。
        com.mojang.blaze3d.platform.NativeImage nativeImg =
            new com.mojang.blaze3d.platform.NativeImage(
                com.mojang.blaze3d.platform.NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = img.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                int r = (argb >> 16) & 0xFF;
                int g = (argb >> 8)  & 0xFF;
                int b =  argb        & 0xFF;
                int abgr = (a << 24) | (b << 16) | (g << 8) | r;
                nativeImg.setPixelRGBA(x, y, abgr);
            }
        }

        ResourceLocation loc = ResourceUtil.createInstance(WinFrame.MOD_ID, "icon/" + sanitize(iconId));

        // 纹理注册必须在主渲染线程执行
        Minecraft.getInstance().execute(() -> {
            DynamicTexture tex = new DynamicTexture(nativeImg);
            Minecraft.getInstance().getTextureManager().register(loc, tex);
        });

        return loc;
    }

    /** 在 PATH 中搜索可执行文件。 */
    @Nullable
    private static File findOnPath(String name) {
        String path = System.getenv("PATH");
        if (path == null) return null;
        for (String dir : path.split(File.pathSeparator)) {
            File f = new File(dir, name);
            if (f.exists()) return f;
            f = new File(dir, name + ".exe");
            if (f.exists()) return f;
        }
        return null;
    }

    private static String sanitize(String id) {
        return id.toLowerCase().replaceAll("[^a-z0-9_.-]", "_");
    }
}
