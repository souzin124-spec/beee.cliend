package me.beee.combat;

import java.util.List;
import me.beee.api.ChoiceSetting;
import me.beee.social.Friends;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

public final class SpearSwapModule extends SwapModule {
    private static final double SPEAR_REACH = 4.5;

    public final ChoiceSetting when = (ChoiceSetting) add(new ChoiceSetting("When", "", "Out of reach",
            () -> List.of("Out of reach", "Every attack")));

    public SpearSwapModule() {
        super("Spear Swap", "Jab with your spear, then swap back");
    }

    @Override
    protected int choose(MinecraftClient mc) {
        if (mc.crosshairTarget instanceof EntityHitResult hit) {
            if (when.get().equals("Out of reach") || Friends.is(hit.getEntity())) return -1;
        } else if (when.get().equals("Out of reach") && !aimedAtPlayer(mc)) {
            return -1;
        }
        return CombatUtil.hotbar(mc.player, s -> s.isIn(SPEARS));
    }

    private static boolean aimedAtPlayer(MinecraftClient mc) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d end = eye.add(mc.player.getRotationVector().multiply(SPEAR_REACH));
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p != mc.player && p.isAlive() && !Friends.is(p) && p.getBoundingBox().raycast(eye, end).isPresent()
                    && mc.player.canSee(p)) return true;
        }
        return false;
    }
}
