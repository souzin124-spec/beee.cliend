package me.beee.cosmetic;

import java.util.concurrent.ThreadLocalRandom;
import me.beee.module.HaloModule;
import me.beee.module.ModuleManager;
import me.beee.module.WingsModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;

/** Client-only dust. Skipped in first person so it never blocks your view. */
public final class CosmeticParticles {
    private static int ticks;

    private CosmeticParticles() {
    }

    public static void tick(MinecraftClient mc) {
        PlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.isPaused() || player.isInvisible()
                || mc.options.getPerspective().isFirstPerson()) return;
        ticks++;
        double yaw = Math.toRadians(mc.player.bodyYaw);
        double leftX = Math.cos(yaw), leftZ = Math.sin(yaw);
        double backX = Math.sin(yaw), backZ = -Math.cos(yaw);
        double neck = player.isSneaking() ? 1.15 : player.isGliding() || player.isSwimming() ? 0.5 : 1.41;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        WingsModule wings = ModuleManager.WINGS;
        if (wings.isToggled() && wings.particles.get() && ticks % 3 == 0) {
            double out = (rnd.nextBoolean() ? 1 : -1) * rnd.nextDouble(0.3, 1.2) * wings.size.get();
            double back = 0.2 + Math.abs(out) * 0.45;
            mc.world.addParticleClient(new DustParticleEffect(rnd.nextBoolean() ? 0xB0203F : 0x7A2BD0, 0.6f),
                    player.getX() + leftX * out + backX * back,
                    player.getY() + neck - rnd.nextDouble(0, 0.8),
                    player.getZ() + leftZ * out + backZ * back, 0, 0, 0);
        }

        HaloModule halo = ModuleManager.HALO;
        if (halo.isToggled() && halo.particles.get() && ticks % 2 == 0) {
            double a = (ticks / 2 % 8) * Math.PI / 4 - halo.angle();
            double r = HaloMesh.TIP * halo.size.get() * 0.94;
            double x = Math.cos(a) * r, z = Math.sin(a) * r;
            double y = neck + (0.5 + halo.height.get() / 16.0) * 0.94;
            mc.world.addParticleClient(new DustParticleEffect(0xFFC04D, 0.5f),
                    player.getX() + leftX * x + backX * z,
                    player.getY() + y,
                    player.getZ() + leftZ * x + backZ * z, 0, 0, 0);
        }
    }
}
