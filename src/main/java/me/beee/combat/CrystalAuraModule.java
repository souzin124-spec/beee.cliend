package me.beee.combat;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/** Breaks the most damaging crystal, then places the best new one. Never exceeds the self-damage limit. */
public final class CrystalAuraModule extends Module {
    public final SliderSetting range = (SliderSetting) add(new SliderSetting("Target range", "", 8, 3, 12, 0.5f));
    public final Setting<Boolean> place = add(new Setting<>("Place", "", true));
    public final Setting<Boolean> explode = add(new Setting<>("Break", "", true));
    public final Setting<Boolean> autoSwitch = add(new Setting<>("Auto switch", "Use crystals from hotbar", true));
    public final SliderSetting minDamage = (SliderSetting) add(new SliderSetting("Min damage", "", 6, 1, 20, 0.5f));
    public final SliderSetting maxSelf = (SliderSetting) add(new SliderSetting("Max self damage", "", 8, 0, 20, 0.5f));
    public final SliderSetting delay = (SliderSetting) add(new SliderSetting("Delay", "Ticks between actions", 2, 0, 10, 1));

    private int wait;

    public CrystalAuraModule() {
        super("Crystal Aura", "Automatic end crystals", Category.COMBAT);
    }

    private boolean safe(ClientPlayerEntity p, float self) {
        return p.isCreative() || (self <= maxSelf.get() && self < CombatUtil.health(p) - 2);
    }

    public void tick(MinecraftClient mc) {
        if (wait > 0) {
            wait--;
            return;
        }
        if (!isToggled() || !CombatUtil.ready(mc) || mc.player.isUsingItem()) return;
        PlayerEntity target = CombatUtil.nearest(mc, range.get());
        if (target == null) return;
        if ((explode.get() && breakBest(mc, target)) || (place.get() && placeBest(mc, target))) {
            wait = Math.round(delay.get());
        }
    }

    private boolean breakBest(MinecraftClient mc, PlayerEntity target) {
        ClientPlayerEntity player = mc.player;
        double reach = player.getEntityInteractionRange();
        EndCrystalEntity best = null;
        float bestDamage = minDamage.get();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof EndCrystalEntity crystal) || e.isRemoved()) continue;
            Box box = e.getBoundingBox();
            if (box.squaredMagnitude(player.getEyePos()) > reach * reach) continue;
            Vec3d at = new Vec3d(e.getX(), e.getY(), e.getZ());
            float damage = Explosions.damage(mc, target, at, Explosions.CRYSTAL, null, null);
            if (damage < bestDamage
                    || !CombatUtil.sparesFriends(mc, at, Explosions.CRYSTAL, null, maxSelf.get())
                    || !safe(player, Explosions.damage(mc, player, at, Explosions.CRYSTAL, null, null))) continue;
            best = crystal;
            bestDamage = damage;
        }
        if (best == null) return false;
        mc.interactionManager.attackEntity(player, best);
        player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    private boolean placeBest(MinecraftClient mc, PlayerEntity target) {
        ClientPlayerEntity player = mc.player;
        int slot;
        if (player.getOffHandStack().isOf(Items.END_CRYSTAL)) slot = -1;
        else if (player.getMainHandStack().isOf(Items.END_CRYSTAL)) slot = player.getInventory().getSelectedSlot();
        else if (autoSwitch.get()) {
            slot = CombatUtil.hotbar(player, s -> s.isOf(Items.END_CRYSTAL));
            if (slot < 0) return false;
        } else return false;

        BlockPos best = null;
        float bestDamage = minDamage.get();
        for (BlockPos base : BlockPos.iterateOutwards(target.getBlockPos(), 4, 3, 4)) {
            var state = mc.world.getBlockState(base);
            if (!state.isOf(Blocks.OBSIDIAN) && !state.isOf(Blocks.BEDROCK)) continue;
            BlockPos up = base.up();
            if (!mc.world.getBlockState(up).isAir()
                    || !CombatUtil.inReach(player, CombatUtil.facePoint(base, Direction.UP))) continue;
            Box space = new Box(up.getX(), up.getY(), up.getZ(), up.getX() + 1, up.getY() + 2, up.getZ() + 1);
            if (!mc.world.getOtherEntities(null, space).isEmpty()) continue;
            Vec3d at = new Vec3d(up.getX() + 0.5, up.getY(), up.getZ() + 0.5);
            float damage = Explosions.damage(mc, target, at, Explosions.CRYSTAL, null, null);
            if (damage < bestDamage
                    || !CombatUtil.sparesFriends(mc, at, Explosions.CRYSTAL, null, maxSelf.get())
                    || !safe(player, Explosions.damage(mc, player, at, Explosions.CRYSTAL, null, null))) continue;
            best = base.toImmutable();
            bestDamage = damage;
        }
        return best != null && CombatUtil.click(mc, slot, best, Direction.UP);
    }
}
