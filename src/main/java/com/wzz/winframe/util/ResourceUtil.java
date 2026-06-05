package com.wzz.winframe.util;

import com.wzz.winframe.WinFrame;
import net.minecraft.resources.ResourceLocation;

public class ResourceUtil {
    public static ResourceLocation createInstance(String path) {
        return ResourceLocation.fromNamespaceAndPath(WinFrame.MOD_ID, path);
    }

    public static ResourceLocation createInstanceWithColon(String all) {
        String namespace;
        String path;
        if (all.contains(":")) {
            int colonIndex = all.indexOf(":");
            namespace = all.substring(0, colonIndex);
            path = all.substring(colonIndex + 1);
        } else {
            namespace = WinFrame.MOD_ID;
            path = all;
        }
        return createInstance(namespace, path);
    }

    public static ResourceLocation createInstance(String name, String path) {
        return ResourceLocation.fromNamespaceAndPath(name, path);
    }

    public static ResourceLocation createInstanceNoNamespace(String path) {
        return ResourceLocation.parse(path);
    }
}
