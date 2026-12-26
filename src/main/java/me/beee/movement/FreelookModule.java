package me.beee.movement;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Look around in third person without changing where you walk or aim. */
public final class FreelookModule extends CameraModule {
    public final SliderSetting distance = (SliderSetting) add(new SliderSetting("Distance", "", 4, 1, 12, 0.5f));
    public final Setting<Boolean> hold = add(new Setting<>("Hold keybind", "Off = press to toggle", false));

    public FreelookModule() {
        super("Freelook", "Orbit the camera", Category.PLAYER);
    }

    @Override
    public Vec3d position(MinecraftClient mc, float tickProgress) {
        Vec3d eye = mc.player.getCameraPosVec(tickProgress);
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        Vec3d back = new Vec3d(Math.sin(y) * Math.cos(p), Math.sin(p), -Math.cos(y) * Math.cos(p));
        Vec3d end = eye.add(back.multiply(distance.get()));
        HitResult hit = mc.world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.VISUAL,
                RaycastContext.FluidHandling.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return end;
        return eye.add(back.multiply(Math.max(0, hit.getPos().distanceTo(eye) - 0.2)));
    }
}
