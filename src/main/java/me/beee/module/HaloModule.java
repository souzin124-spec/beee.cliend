package me.beee.module;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;

/** A golden wheel spinning above your head. */
public final class HaloModule extends Module {
    public final SliderSetting size = (SliderSetting) add(new SliderSetting("Size", "", 1, 0.5f, 2, 0.1f));
    public final SliderSetting speed = (SliderSetting) add(new SliderSetting("Spin speed", "Degrees per second", 60, -360, 360, 10));
    public final SliderSetting height = (SliderSetting) add(new SliderSetting("Height", "Pixels above head", 5, 1, 16, 1));
    public final Setting<Boolean> particles = add(new Setting<>("Particles", "Gold dust", true));

    public HaloModule() {
        super("Halo", "Spinning gold ring", Category.HUD);
    }

    /** Shared by the model and the particles so they stay in step. Radians. */
    public float angle() {
        return (float) Math.toRadians((AnimationsModule.time() * speed.get()) % 360);
    }
}
