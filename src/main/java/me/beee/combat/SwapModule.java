package me.beee.combat;

import me.beee.api.Category;
import me.beee.module.Module;
import me.beee.api.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

/** Switches to another hotbar item for one attack, then switches back. */
public abstract class SwapModule extends Module {
    static final TagKey<net.minecraft.item.Item> SPEARS =
            TagKey.of(RegistryKeys.ITEM, Identifier.of("minecraft", "spears"));

    public final SliderSetting back = (SliderSetting) add(new SliderSetting("Swap back", "Ticks", 2, 1, 10, 1));

    private int previous = -1, used, wait;

    protected SwapModule(String name, String description) {
        super(name, description, Category.COMBAT);
    }

    static boolean melee(ItemStack s) {
        return s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.AXES);
    }

    /** Hotbar slot to use for this attack, or -1 to leave it alone. */
    protected abstract int choose(MinecraftClient mc);

    /** Runs just before the game handles an attack press. */
    boolean beforeAttack(MinecraftClient mc) {
        if (!isToggled() || !CombatUtil.ready(mc) || previous >= 0) return false;
        ClientPlayerEntity player = mc.player;
        if (!melee(player.getMainHandStack())) return false;
        int slot = choose(mc);
        if (slot < 0) return false;
        previous = player.getInventory().getSelectedSlot();
        used = slot;
        wait = Math.round(back.get());
        player.getInventory().setSelectedSlot(slot);
        return true;
    }

    void tick(MinecraftClient mc) {
        if (previous < 0 || --wait > 0) return;
        // Leave it if you scrolled elsewhere in the meantime.
        if (mc.player != null && mc.player.getInventory().getSelectedSlot() == used) {
            mc.player.getInventory().setSelectedSlot(previous);
        }
        previous = -1;
    }
}
