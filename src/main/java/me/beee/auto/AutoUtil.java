package me.beee.auto;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

final class AutoUtil {
    private AutoUtil() {
    }

    static boolean ready(MinecraftClient mc) {
        return mc.player != null && mc.world != null && mc.interactionManager != null && mc.currentScreen == null
                && !mc.isPaused() && mc.player.isAlive() && !mc.player.isSpectator() && !mc.player.isUsingItem();
    }

    static void say(String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.sendMessage(Text.literal("[beee] " + text), true);
    }

    static float[] angles(ClientPlayerEntity p, Vec3d target) {
        Vec3d d = target.subtract(p.getEyePos());
        return new float[]{(float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90,
                (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)))};
    }

    /** Turns the view toward a point at a limited speed. True once it is on target. */
    static boolean turn(ClientPlayerEntity p, Vec3d target, float degreesPerSecond) {
        float[] want = angles(p, target);
        float yaw = MathHelper.wrapDegrees(want[0] - p.getYaw()), pitch = want[1] - p.getPitch();
        float length = (float) Math.hypot(yaw, pitch);
        float step = length < 0.01f ? 1 : Math.min(1, degreesPerSecond / 20f / length);
        p.setYaw(p.getYaw() + yaw * step);
        p.setPitch(MathHelper.clamp(p.getPitch() + pitch * step, -90, 90));
        return step >= 1;
    }
}
