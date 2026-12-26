package me.beee.movement;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

/** The camera flies on its own while your body stays put. */
public final class FreecamModule extends CameraModule {
    public final SliderSetting speed = (SliderSetting) add(new SliderSetting("Speed", "Blocks per second", 10, 2, 50, 1));
    public final Setting<Boolean> offOnDamage = add(new Setting<>("Off when hurt", "", true));

    private Vec3d position = Vec3d.ZERO;
    private long last;
    private boolean culling = true;

    public FreecamModule() {
        super("Freecam", "Fly the camera around", Category.PLAYER);
    }

    @Override
    protected void start(MinecraftClient mc) {
        position = mc.player.getEyePos();
        last = System.nanoTime();
        culling = mc.chunkCullingEnabled;
        mc.chunkCullingEnabled = false; // otherwise chunks vanish when the camera is inside blocks
    }

    @Override
    protected void stop(MinecraftClient mc) {
        mc.chunkCullingEnabled = culling;
    }

    @Override
    public void tick(MinecraftClient mc) {
        super.tick(mc);
        if (isToggled() && offOnDamage.get() && mc.player.hurtTime > 0) disable();
    }

    /** Moves by the movement keys and returns the new camera position. Called each frame. */
    @Override
    public Vec3d position(MinecraftClient mc, float tickProgress) {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - last) / 1_000_000_000.0);
        last = now;
        if (mc.currentScreen != null) return position;
        var o = mc.options;
        int forward = (o.forwardKey.isPressed() ? 1 : 0) - (o.backKey.isPressed() ? 1 : 0);
        int side = (o.leftKey.isPressed() ? 1 : 0) - (o.rightKey.isPressed() ? 1 : 0);
        int up = (o.jumpKey.isPressed() ? 1 : 0) - (o.sneakKey.isPressed() ? 1 : 0);
        double rad = Math.toRadians(yaw);
        double step = speed.get() * dt * (o.sprintKey.isPressed() ? 2 : 1);
        position = position.add((-Math.sin(rad) * forward + Math.cos(rad) * side) * step, up * step,
                (Math.cos(rad) * forward + Math.sin(rad) * side) * step);
        return position;
    }
}
