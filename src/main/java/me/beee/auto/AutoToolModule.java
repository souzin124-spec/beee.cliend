package me.beee.auto;

import me.beee.api.Category;
import me.beee.module.Module;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

/** Selects the fastest suitable hotbar tool; keeps your item if there is none. */
public final class AutoToolModule extends Module {
    public AutoToolModule() {
        super("Auto Tool", "Picks the right tool for the block", Category.AUTOMATIC);
    }

    static boolean worn(ItemStack s) {
        // While Auto Mine runs, pickaxes keep the higher, user-chosen reserve.
        int floor = Auto.MINE.isToggled() && s.isIn(ItemTags.PICKAXES) ? Math.round(Auto.MINE.minDurability.get()) : 5;
        return s.isDamageable() && s.getMaxDamage() - s.getDamage() <= floor;
    }

    void select(ClientPlayerEntity player, BlockState state) {
        int best = -1;
        float speed = 1;
        for (int i = 0; i < 9; i++) {
            ItemStack s = player.getInventory().getStack(i);
            if (worn(s) || state.isToolRequired() && !s.isSuitableFor(state)) continue;
            float v = s.getMiningSpeedMultiplier(state);
            if (v > speed) {
                speed = v;
                best = i;
            }
        }
        ItemStack held = player.getMainHandStack();
        if (best >= 0 && (worn(held) || speed > held.getMiningSpeedMultiplier(state))) {
            player.getInventory().setSelectedSlot(best);
        }
    }

    /** Standalone use: while you hold attack on a block. */
    public void tick(MinecraftClient mc) {
        if (!isToggled() || Auto.MINE.isToggled() || !AutoUtil.ready(mc) || !mc.options.attackKey.isPressed()) return;
        if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            select(mc.player, mc.world.getBlockState(hit.getBlockPos()));
        }
    }
}
