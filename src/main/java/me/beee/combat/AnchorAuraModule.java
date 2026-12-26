package me.beee.combat;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Place anchor, charge it, (optionally) put glowstone between you and it, detonate.
 * One step per action. The state is re-read from the world each time, so lag cannot desync it.
 */
public final class AnchorAuraModule extends Module {
    public final SliderSetting range = (SliderSetting) add(new SliderSetting("Target range", "", 6, 3, 10, 0.5f));
    public final Setting<Boolean> safeAnchor = add(new Setting<>("Anchor safe", "Glowstone shield first", true));
    public final SliderSetting minDamage = (SliderSetting) add(new SliderSetting("Min damage", "", 6, 1, 20, 0.5f));
    public final SliderSetting maxSelf = (SliderSetting) add(new SliderSetting("Max self damage", "", 8, 0, 20, 0.5f));
    public final SliderSetting delay = (SliderSetting) add(new SliderSetting("Delay", "Ticks between steps", 2, 1, 10, 1));

    private BlockPos anchor;
    private int wait, attempts;

    public AnchorAuraModule() {
        super("Anchor Aura", "Automatic respawn anchors", Category.COMBAT);
    }

    @Override
    public void onDisable() {
        anchor = null;
    }

    /** True while a sequence is running, so other auras stay out of the way. */
    public boolean tick(MinecraftClient mc) {
        if (!isToggled() || !CombatUtil.ready(mc)) {
            anchor = null;
            return false;
        }
        if (wait > 0) {
            wait--;
            return anchor != null;
        }
        // Anchors only explode outside the Nether. Sneaking would block the right-clicks.
        ClientPlayerEntity player = mc.player;
        if (mc.world.getRegistryKey() == World.NETHER || player.isUsingItem() || player.isSneaking()) return false;
        PlayerEntity target = CombatUtil.nearest(mc, range.get());
        int anchors = CombatUtil.hotbar(player, s -> s.isOf(Items.RESPAWN_ANCHOR));
        int glow = CombatUtil.hotbar(player, s -> s.isOf(Items.GLOWSTONE));
        if (target == null || glow < 0) {
            anchor = null;
            return false;
        }
        if (anchor != null && (++attempts > 12
                || !CombatUtil.inReach(player, Vec3d.ofCenter(anchor)))) anchor = null;

        if (anchor == null) {
            if (anchors < 0) return false;
            BlockPos spot = findSpot(mc, target);
            if (spot == null) return false;
            if (place(mc, anchors, spot)) {
                anchor = spot;
                attempts = 0;
            }
        } else {
            var state = mc.world.getBlockState(anchor);
            if (!state.isOf(Blocks.RESPAWN_ANCHOR)) {
                if (attempts > 3) anchor = null;
            } else if (state.get(RespawnAnchorBlock.CHARGES) == 0) {
                CombatUtil.click(mc, glow, anchor, Direction.UP);
            } else {
                BlockPos shield = safeAnchor.get() ? shieldSpot(mc, anchor) : null;
                if (shield != null && mc.world.getBlockState(shield).isReplaceable()) {
                    if (!place(mc, glow, shield) && attempts > 6) anchor = null;
                } else {
                    detonate(mc, anchor);
                }
            }
        }
        wait = Math.round(delay.get());
        return anchor != null;
    }

    private void detonate(MinecraftClient mc, BlockPos pos) {
        ClientPlayerEntity player = mc.player;
        // Re-check: players move between placing and detonating.
        float self = Explosions.damage(mc, player, Vec3d.ofCenter(pos), Explosions.ANCHOR, pos, null);
        if (!safe(player, self)
                || !CombatUtil.sparesFriends(mc, Vec3d.ofCenter(pos), Explosions.ANCHOR, pos, maxSelf.get())) return;
        if (player.getOffHandStack().isOf(Items.GLOWSTONE)) return; // the click would charge instead
        int slot = CombatUtil.hotbar(player, s -> !s.isOf(Items.GLOWSTONE) && !s.isOf(Items.RESPAWN_ANCHOR));
        if (slot < 0) slot = CombatUtil.hotbar(player, s -> !s.isOf(Items.GLOWSTONE));
        if (slot >= 0 && CombatUtil.click(mc, slot, pos, Direction.UP)) anchor = null;
    }

    private boolean safe(ClientPlayerEntity p, float self) {
        return p.isCreative() || (self <= maxSelf.get() && self < CombatUtil.health(p) - 2);
    }

    private static boolean free(MinecraftClient mc, BlockPos pos) {
        return mc.world.getBlockState(pos).isReplaceable()
                && mc.world.getOtherEntities(null, new Box(pos), e -> e.isAlive() && !e.isSpectator()
                && !(e instanceof net.minecraft.entity.ItemEntity)).isEmpty();
    }

    /** Places a block against any solid neighbour. */
    private static boolean place(MinecraftClient mc, int slot, BlockPos pos) {
        if (!free(mc, pos)) return false;
        for (Direction d : Direction.values()) {
            BlockPos support = pos.offset(d);
            var state = mc.world.getBlockState(support);
            // Do not click anchors: that would charge or detonate them.
            if (state.isReplaceable() || state.isOf(Blocks.RESPAWN_ANCHOR)) continue;
            Direction face = d.getOpposite();
            if (!CombatUtil.inReach(mc.player, CombatUtil.facePoint(support, face))) continue;
            return CombatUtil.click(mc, slot, support, face);
        }
        return false;
    }

    /** The cell next to the anchor on your side, or null if you are not beside it. */
    private static BlockPos shieldSpot(MinecraftClient mc, BlockPos pos) {
        double dx = mc.player.getX() - (pos.getX() + 0.5), dz = mc.player.getZ() - (pos.getZ() + 0.5);
        Direction d = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST)
                : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        BlockPos shield = pos.offset(d);
        return free(mc, shield) || !mc.world.getBlockState(shield).isReplaceable() ? shield : null;
    }

    private BlockPos findSpot(MinecraftClient mc, PlayerEntity target) {
        BlockPos best = null;
        float bestScore = -Float.MAX_VALUE;
        for (BlockPos p : BlockPos.iterateOutwards(target.getBlockPos().up(), 2, 2, 2)) {
            if (!free(mc, p) || !CombatUtil.inReach(mc.player, Vec3d.ofCenter(p))) continue;
            Vec3d at = Vec3d.ofCenter(p);
            float damage = Explosions.damage(mc, target, at, Explosions.ANCHOR, p, null);
            if (damage < minDamage.get()
                    || !CombatUtil.sparesFriends(mc, at, Explosions.ANCHOR, p, maxSelf.get())) continue;
            BlockPos shield = safeAnchor.get() ? shieldSpot(mc, p) : null;
            float self = Explosions.damage(mc, mc.player, at, Explosions.ANCHOR, p, shield);
            if (!safe(mc.player, self) || damage - self * 0.5f <= bestScore) continue;
            best = p.toImmutable();
            bestScore = damage - self * 0.5f;
        }
        return best;
    }
}
