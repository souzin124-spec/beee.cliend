package me.beee.auto;

import java.util.function.Predicate;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;

final class InventoryUtil {
    private InventoryUtil() {
    }

    /** First matching slot below limit (9 = hotbar, 36 = whole inventory), or -1. */
    static int find(ClientPlayerEntity player, int limit, Predicate<ItemStack> test) {
        for (int i = 0; i < limit; i++) {
            ItemStack s = player.getInventory().getStack(i);
            if (!s.isEmpty() && test.test(s)) return i;
        }
        return -1;
    }

    static int count(ClientPlayerEntity player, Item item) {
        int n = 0;
        for (int i = 0; i <= 40; i++) {
            if (i >= 36 && i < 40) continue; // armour
            ItemStack s = player.getInventory().getStack(i);
            if (s.isOf(item)) n += s.getCount();
        }
        return n;
    }

    /**
     * Swaps an inventory slot into the hotbar.
     *
     * @return the hotbar slot now holding the item, or -1 if it cannot be moved right now
     */
    static int toHotbar(MinecraftClient mc, int slot, int fallback, Predicate<ItemStack> keep) {
        if (slot < 9) return slot;
        ClientPlayerEntity player = mc.player;
        if (player.currentScreenHandler != player.playerScreenHandler
                || !player.currentScreenHandler.getCursorStack().isEmpty()) return -1;
        int target = -1;
        for (int i = 0; i < 9 && target < 0; i++) {
            if (player.getInventory().getStack(i).isEmpty()) target = i;
        }
        for (int i = 0; i < 9 && target < 0; i++) {
            ItemStack s = player.getInventory().getStack(i);
            if (s.getItem() instanceof BlockItem && !keep.test(s)) target = i;
        }
        // Never push a tool out if anything else can go.
        for (int n = 0; n < 9 && target < 0; n++) {
            int i = (fallback + n) % 9;
            if (!player.getInventory().getStack(i).isDamageable()) target = i;
        }
        if (target < 0) return -1;
        mc.interactionManager.clickSlot(player.playerScreenHandler.syncId, slot, target, SlotActionType.SWAP, player);
        return target;
    }
}