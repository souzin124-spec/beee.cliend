package me.beee.combat;

import java.util.List;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.SlotActionType;

/** Keeps a chosen hotbar slot stocked from your inventory and selects it when health is low. */
public final class MainhandModule extends Module {
    public final ChoiceSetting item = (ChoiceSetting) add(new ChoiceSetting("Item", "", "Totem",
            () -> List.of("Totem", "Crystal", "Golden apple", "Sword")));
    public final SliderSetting slot = (SliderSetting) add(new SliderSetting("Hotbar slot", "", 9, 1, 9, 1));
    public final ChoiceSetting select = (ChoiceSetting) add(new ChoiceSetting("Hold it", "", "Low health",
            () -> List.of("Low health", "Always", "Never")));
    public final SliderSetting health = (SliderSetting) add(new SliderSetting("Low health is", "Health points", 8, 1, 36, 1));
    public final SliderSetting delay = (SliderSetting) add(new SliderSetting("Delay", "Ticks", 3, 0, 20, 1));

    private int wait;
    private boolean low;

    public MainhandModule() {
        super("Mainhand", "Keeps an item ready in your hotbar", Category.COMBAT);
    }

    private boolean matches(ItemStack s) {
        return item.get().equals("Sword") ? s.isIn(ItemTags.SWORDS) : s.isOf(OffhandModule.itemFor(item.get()));
    }

    public void tick(MinecraftClient mc) {
        if (wait > 0) {
            wait--;
            return;
        }
        if (!isToggled() || !CombatUtil.ready(mc)) return;
        ClientPlayerEntity player = mc.player;
        if (!player.currentScreenHandler.getCursorStack().isEmpty() || player.isUsingItem()) return;
        int target = Math.round(slot.get()) - 1;

        if (!matches(player.getInventory().getStack(target))) {
            // Inventory first, then other hotbar slots. The off hand is never touched.
            int from = -1;
            for (int n = 9; n < 45 && from < 0; n++) {
                int index = n < 36 ? n : n - 36;
                if (index != target && matches(player.getInventory().getStack(index))) from = n;
            }
            if (from >= 0) {
                mc.interactionManager.clickSlot(player.playerScreenHandler.syncId, from, target,
                        SlotActionType.SWAP, player);
                wait = Math.round(delay.get());
            }
            return;
        }
        boolean nowLow = CombatUtil.health(player) <= health.get();
        // "Low health" switches once per drop, so you can still scroll away afterwards.
        if (select.get().equals("Always") || select.get().equals("Low health") && nowLow && !low) {
            player.getInventory().setSelectedSlot(target);
        }
        low = nowLow;
    }
}
