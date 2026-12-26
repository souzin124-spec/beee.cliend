package me.beee.combat;

import java.util.List;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Keeps an item in the off hand with a single swap click. It only looks at your own inventory
 * and does nothing while any screen or container is open.
 */
public final class OffhandModule extends Module {
    private static final int OFFHAND_BUTTON = 40;

    public final ChoiceSetting item = (ChoiceSetting) add(new ChoiceSetting("Item", "", "Totem",
            () -> List.of("Totem", "Crystal", "Golden apple", "Shield")));
    public final SliderSetting totemHealth = (SliderSetting) add(new SliderSetting("Totem below", "Health", 14, 0, 36, 1));
    public final Setting<Boolean> falling = add(new Setting<>("Totem when falling", "", true));
    public final SliderSetting delay = (SliderSetting) add(new SliderSetting("Delay", "Ticks", 2, 0, 20, 1));

    private int wait;

    public OffhandModule() {
        super("Offhand", "Smart off-hand item", Category.COMBAT);
    }

    static Item itemFor(String name) {
        return switch (name) {
            case "Crystal" -> Items.END_CRYSTAL;
            case "Golden apple" -> Items.GOLDEN_APPLE;
            case "Shield" -> Items.SHIELD;
            default -> Items.TOTEM_OF_UNDYING;
        };
    }

    /** Screen slot id (9-44) of the item in your own inventory, hotbar last, or -1. */
    static int find(ClientPlayerEntity p, Item wanted, int skipHotbar) {
        for (int i = 9; i < 36; i++) {
            if (p.getInventory().getStack(i).isOf(wanted)) return i;
        }
        for (int i = 0; i < 9; i++) {
            if (i != skipHotbar && p.getInventory().getStack(i).isOf(wanted)) return 36 + i;
        }
        return -1;
    }

    public void tick(MinecraftClient mc) {
        if (wait > 0) {
            wait--;
            return;
        }
        if (!isToggled() || !CombatUtil.ready(mc)) return;
        ClientPlayerEntity player = mc.player;
        if (!player.currentScreenHandler.getCursorStack().isEmpty()) return;

        boolean danger = CombatUtil.health(player) <= totemHealth.get()
                || (falling.get() && player.fallDistance > 8);
        Item wanted = danger ? Items.TOTEM_OF_UNDYING : itemFor(item.get());
        // Do not interrupt eating or blocking unless a totem is needed.
        if (!danger && player.isUsingItem()) return;
        if (player.getOffHandStack().isOf(wanted)) return;
        int slot = find(player, wanted, -1);
        if (slot < 0 && wanted != Items.TOTEM_OF_UNDYING && !player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            slot = find(player, Items.TOTEM_OF_UNDYING, -1); // ran out: fall back to a totem
        }
        if (slot < 0) return;
        mc.interactionManager.clickSlot(player.playerScreenHandler.syncId, slot, OFFHAND_BUTTON,
                SlotActionType.SWAP, player);
        wait = Math.round(delay.get());
    }
}
