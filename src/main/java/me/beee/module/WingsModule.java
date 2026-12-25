package me.beee.module;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;

/** Cosmetic wings, shown with or without an elytra. Replaces your elytra model while on. */
public final class WingsModule extends Module {
    public final SliderSetting size = (SliderSetting) add(new SliderSetting("Size", "", 1, 0.5f, 2, 0.1f));
    public final SliderSetting speed = (SliderSetting) add(new SliderSetting("Flap speed", "", 0.8f, 0, 3, 0.1f));
    public final Setting<Boolean> particles = add(new Setting<>("Particles", "Red and purple dust", true));

    public WingsModule() {
        super("Dragon Wings", "Wings with a soft particle trail", Category.HUD);
    }
}
