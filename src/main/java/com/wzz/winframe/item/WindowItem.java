package com.wzz.winframe.item;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import org.jetbrains.annotations.Nullable;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.bridge.WFToplevel;
import com.wzz.winframe.desktop.DesktopEntry;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 1.20.1 移植：原版用 DataComponent<Long> 存储 native 句柄，1.20.1 无 data component，
 * 改用 NBT（CompoundTag, key="window_handle"）。其余交互逻辑（举起窗口物品）保留原版。
 */
public class WindowItem extends Item {

    // ── 注册 ─────────────────────────────────────────────────────────────────
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, WinFrame.MOD_ID);

    public static final RegistryObject<WindowItem> WINDOW =
            ITEMS.register("window", WindowItem::new);

    /** NBT key：存储 WFToplevel 的 native 句柄（long）。替代原版的 WINDOW_HANDLE data component。 */
    public static final String NBT_HANDLE = "window_handle";

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    // ── 物品逻辑 ─────────────────────────────────────────────────────────────
    public static final Component BROKEN_WINDOW_TEXT  = Component.literal("Broken Window");
    public static final Component UNKNOWN_WINDOW_TEXT = Component.literal("Unknown Window");

    public WindowItem() {
        super(new Properties().stacksTo(1));
    }

    // ── NBT 句柄存取（统一入口，WindowItemManager 也用）────────────────────────

    public static void setHandle(ItemStack stack, long handle) {
        stack.getOrCreateTag().putLong(NBT_HANDLE, handle);
    }

    @Override
    public void onInventoryTick(ItemStack stack, Level level, Player player, int slotIndex, int selectedIndex) {
        super.onInventoryTick(stack, level, player, slotIndex, selectedIndex);
        if (stack.getDisplayName().getString().contains("Broken Window"))
            stack.setCount(0);
    }

    @Nullable
    public static Long getHandle(ItemStack stack) {
        if (stack == null || !stack.hasTag()) return null;
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(NBT_HANDLE)) return null;
        return tag.getLong(NBT_HANDLE);
    }

    public static ItemStack createItem(WFToplevel toplevel) {
        ItemStack stack = new ItemStack(WINDOW.get(), 1);
        setHandle(stack, toplevel.getHandle());
        return stack;
    }

    @Nullable
    public static WFToplevel getToplevel(ItemStack stack) {
        Long data = getHandle(stack);
        if (data == null) return null;
        if (WinFrame.instance == null || WinFrame.instance.bridge == null) return null;
        return WinFrame.instance.bridge.getToplevel(data);
    }

    @Override
    public Component getName(ItemStack stack) {
        WFToplevel toplevel = getToplevel(stack);
        if (toplevel == null) return BROKEN_WINDOW_TEXT;

        if (WinFrame.instance != null && WinFrame.instance.desktopManager != null) {
            DesktopEntry entry = WinFrame.instance.desktopManager.getEntries().stream()
                    .filter(e -> e.appId != null && e.appId.equalsIgnoreCase(toplevel.appID))
                    .findFirst().orElse(null);
            if (entry != null && entry.name != null)
                return Component.literal(entry.name);
        }
        if (toplevel.title != null && !toplevel.title.isBlank())
            return Component.literal(toplevel.title);
        return UNKNOWN_WINDOW_TEXT;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                List<Component> list, TooltipFlag flag) {
        Long handle = getHandle(stack);
        if (handle != null) {
            list.add(Component.literal("Handle: 0x" + Long.toHexString(handle))
                    .withStyle(ChatFormatting.DARK_GRAY));
            WFToplevel t = getToplevel(stack);
            if (t != null && t.title != null)
                list.add(Component.literal(t.title).withStyle(ChatFormatting.GRAY));
        }
    }

    // ── 举起窗口物品的交互（替代原版 UseEffects 组件）──────────────────────────

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        WFToplevel toplevel = getToplevel(stack);
        if (toplevel == null) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!level.isClientSide()) return;
        if (entity != Minecraft.getInstance().player) return;
        WinFrame.instance.startUsingWindowItem();
    }

    /** 第一人称举起动画：用 BOW 持续姿态替代 1.21 的 UseEffects 组件。 */
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
    @Override public int getUseDuration(ItemStack stack) { return 72000; }

    // ── 客户端渲染器注册（替代原版 SpecialModelRenderer 体系）────────────────────

    @Override
    public void initializeClient(Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer bewlr;
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (bewlr == null) bewlr = new com.wzz.winframe.render.model.WindowSpecialRenderer();
                return bewlr;
            }
        });
    }
}
