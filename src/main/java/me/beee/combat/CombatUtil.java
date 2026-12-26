package me.beee.combat;

import java.util.Comparator;
import java.util.function.Predicate;
import me.beee.social.Friends;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.Hand;

/** Shared targeting and inventory helpers. */
final class CombatUtil {
    private CombatUtil() {
    }

    /** True when it is safe to act: alive, in game, no screen or container open. */
    static boolean ready(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        return p != null && mc.world != null && mc.interactionManager != null && mc.currentScreen == null
                && p.isAlive() && !p.isSpectator() && p.currentScreenHandler == p.playerScreenHandler;
    }

    static float health(PlayerEntity p) {
        return p.getHealth() + p.getAbsorptionAmount();
    }

    static PlayerEntity nearest(MinecraftClient mc, double range) {
        return mc.world.getPlayers().stream()
                .filter(p -> p != mc.player && p.isAlive() && !p.isSpectator() && !p.isCreative()
                        && !mc.player.isTeammate(p) && !Friends.is(p) && mc.player.distanceTo(p) <= range)
                .min(Comparator.comparingDouble((PlayerEntity p) -> mc.player.squaredDistanceTo(p)))
                .orElse(null);
    }

    /** True if this blast would hurt no friend by more than the limit. */
    static boolean sparesFriends(MinecraftClient mc, Vec3d at, float power, BlockPos ignore, float limit) {
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p != mc.player && Friends.is(p)
                    && Explosions.damage(mc, p, at, power, ignore, null) > limit) return false;
        }
        return true;
    }

    /** Hotbar slot holding a matching stack, or -1. */
    static int hotbar(ClientPlayerEntity p, Predicate<ItemStack> match) {
        for (int i = 0; i < 9; i++) {
            if (match.test(p.getInventory().getStack(i))) return i;
        }
        return -1;
    }

    /**
     * Right-clicks a block face. A hotbar slot is selected for the click and then restored;
     * pass slot -1 to use the off hand.
     */
    static boolean click(MinecraftClient mc, int slot, BlockPos pos, Direction side) {
        ClientPlayerEntity p = mc.player;
        Hand hand = slot < 0 ? Hand.OFF_HAND : Hand.MAIN_HAND;
        int before = p.getInventory().getSelectedSlot();
        if (slot >= 0) p.getInventory().setSelectedSlot(slot);
        Vec3d point = facePoint(pos, side);
        boolean ok = mc.interactionManager.interactBlock(p, hand,
                new BlockHitResult(point, side, pos, false)).isAccepted();
        if (ok) p.swingHand(hand);
        if (slot >= 0) p.getInventory().setSelectedSlot(before);
        return ok;
    }

    static Vec3d facePoint(BlockPos pos, Direction side) {
        return new Vec3d(pos.getX() + 0.5 + side.getOffsetX() * 0.5, pos.getY() + 0.5 + side.getOffsetY() * 0.5,
                pos.getZ() + 0.5 + side.getOffsetZ() * 0.5);
    }

    static boolean inReach(ClientPlayerEntity p, Vec3d point) {
        double r = p.getBlockInteractionRange();
        return p.getEyePos().squaredDistanceTo(point) <= r * r;
    }
}
