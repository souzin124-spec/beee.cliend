package me.beee.movement;

import me.beee.api.Category;
import me.beee.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Shared by Freecam and Freelook: a camera with its own angles. */
public abstract class CameraModule extends Module {
    protected float yaw, pitch;
    private Perspective previous;
    private Object world;

    protected CameraModule(String name, String description, Category category) {
        super(name, description, category);
    }

    @Override
    public boolean persistent() {
        return false;
    }

    public float yaw() { return yaw; }
    public float pitch() { return pitch; }

    /** Mouse or touch movement, in the same units the player would receive. */
    public void turn(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch = MathHelper.clamp(pitch + (float) dy * 0.15f, -90, 90);
    }

    public abstract Vec3d position(MinecraftClient mc, float tickProgress);

    protected void start(MinecraftClient mc) {
    }

    protected void stop(MinecraftClient mc) {
    }

    @Override
    public void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) {
            disable();
            return;
        }
        yaw = mc.player.getYaw();
        pitch = mc.player.getPitch();
        world = mc.world;
        previous = mc.options.getPerspective();
        mc.options.setPerspective(Perspective.THIRD_PERSON_BACK); // draws your body, hides the hand
        start(mc);
    }

    @Override
    public void onDisable() {
        if (previous == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.options.setPerspective(previous);
        previous = null;
        stop(mc);
    }

    public void tick(MinecraftClient mc) {
        if (isToggled() && (mc.world != world || mc.player == null || !mc.player.isAlive())) disable();
    }
}
