package me.beee.combat;

import java.util.Locale;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;

/**
 * Client-side estimate of explosion damage: cover, difficulty, armor and protection enchantments.
 * Potion resistance of other players is unknown and ignored.
 */
final class Explosions {
    static final float CRYSTAL = 6, ANCHOR = 5;

    private Explosions() {
    }

    /**
     * @param ignore block treated as gone (the exploding anchor), may be null
     * @param shield block treated as present (a planned glowstone), may be null
     */
    static float damage(MinecraftClient mc, PlayerEntity target, Vec3d center, float power,
                        BlockPos ignore, BlockPos shield) {
        double reach = power * 2;
        double distance = Math.sqrt(target.squaredDistanceTo(center)) / reach;
        if (distance > 1) return 0;
        double impact = (1 - distance) * exposure(mc, target.getBoundingBox(), center, ignore, shield);
        float damage = (float) ((impact * impact + impact) / 2 * 7 * reach + 1);

        Difficulty difficulty = mc.world.getDifficulty();
        if (difficulty == Difficulty.PEACEFUL) return 0;
        if (difficulty == Difficulty.EASY) damage = Math.min(damage / 2 + 1, damage);
        else if (difficulty == Difficulty.HARD) damage *= 1.5f;

        float armor = target.getArmor();
        float toughness = (float) target.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS);
        damage *= 1 - MathHelper.clamp(armor - damage / (2 + toughness / 4), armor * 0.2f, 20) / 25;

        int protection = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            for (var entry : target.getEquippedStack(slot).getEnchantments().getEnchantmentEntries()) {
                var key = entry.getKey().getKey();
                if (key.isEmpty()) continue;
                String name = key.get().getValue().getPath().toLowerCase(Locale.ROOT);
                if (name.equals("protection")) protection += entry.getIntValue();
                else if (name.equals("blast_protection")) protection += 2 * entry.getIntValue();
            }
        }
        return damage * (1 - Math.min(protection, 20) / 25f);
    }

    /** Fraction of sample points on the box that can "see" the blast. */
    private static double exposure(MinecraftClient mc, Box box, Vec3d center, BlockPos ignore, BlockPos shield) {
        int open = 0, total = 0;
        for (int x = 0; x <= 2; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 2; z++) {
                    Vec3d from = new Vec3d(MathHelper.lerp(x / 2.0, box.minX, box.maxX),
                            MathHelper.lerp(y / 4.0, box.minY, box.maxY), MathHelper.lerp(z / 2.0, box.minZ, box.maxZ));
                    total++;
                    if (clear(mc, from, center, ignore, shield)) open++;
                }
            }
        }
        return open / (double) total;
    }

    private static boolean clear(MinecraftClient mc, Vec3d from, Vec3d to, BlockPos ignore, BlockPos shield) {
        Vec3d delta = to.subtract(from);
        int steps = (int) Math.ceil(delta.length() / 0.15);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int i = 1; i < steps; i++) {
            double t = i / (double) steps;
            pos.set(MathHelper.floor(from.x + delta.x * t), MathHelper.floor(from.y + delta.y * t),
                    MathHelper.floor(from.z + delta.z * t));
            if (pos.equals(shield)) return false;
            if (pos.equals(ignore)) continue;
            if (!mc.world.getBlockState(pos).getCollisionShape(mc.world, pos).isEmpty()) return false;
        }
        return true;
    }
}
