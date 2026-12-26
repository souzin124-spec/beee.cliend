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
    public final SliderSetting health = (SliderSetting) add(new SliderSetting("Select below", "Health, 0 = never", 8, 0, 36, 1));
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
            // Main inventory only, so it never fights with hotbar layout or the off hand.
            for (int i = 9; i < 36; i++) {
                if (!matches(player.getInventory().getStack(i))) continue;
                mc.interactionManager.clickSlot(player.playerScreenHandler.syncId, i, target,
                        SlotActionType.SWAP, player);
                wait = Math.round(delay.get());
                return;
            }
        }
        // Select once when health drops, so you can still switch away afterwards.
        boolean nowLow = CombatUtil.health(player) <= health.get();
        if (nowLow && !low) {
            int have = matches(player.getInventory().getStack(target)) ? target : CombatUtil.hotbar(player, this::matches);
            if (have >= 0) player.getInventory().setSelectedSlot(have);
            else nowLow = false; // keep trying until one is available
        }
        low = nowLow;
    }
}
