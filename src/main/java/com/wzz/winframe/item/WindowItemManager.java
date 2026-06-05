package com.wzz.winframe.item;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.bridge.WFToplevel;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent.LevelTickEvent;

/**
 * 管理 WindowItem 的自动发放（对应原版 WindowItemManager）。
 * 当新的顶层窗口出现时，给玩家背包添加对应的 WindowItem。
 */
public class WindowItemManager {

    private final WinFrame mod;

    public WindowItemManager(WinFrame mod) {
        this.mod = mod;
    }

    /** 当新 toplevel 出现时，给所有在线玩家发放 WindowItem。 */
    public void giveItemsIfMissing(WFToplevel[] newToplevels) {
        if (newToplevels == null || newToplevels.length == 0) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) return;

        for (WFToplevel toplevel : newToplevels) {
            if (toplevel == null) continue;

            // 检查背包中是否已有该窗口的 item
            boolean alreadyHas = mc.player.getInventory().items.stream()
                    .filter(s -> s.is(WindowItem.WINDOW.get()))
                    .map(WindowItem::getHandle)
                    .anyMatch(h -> h != null && h == toplevel.getHandle());

            if (!alreadyHas) {
                ItemStack stack = WindowItem.createItem(toplevel);
                mc.player.addItem(stack);
                WinFrame.LOGGER.info("[WinFrame] Gave WindowItem for: {}", toplevel.title);
            }
        }
    }

    public void onServerTick(LevelTickEvent event) {
        // 服务端 tick 时清理失效的 WindowItem（窗口已关闭的）
        // 简单实现：留给未来扩展
    }
}
