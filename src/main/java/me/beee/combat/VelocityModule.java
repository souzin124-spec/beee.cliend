package me.beee.combat;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.util.math.Vec3d;

/** Scales the knockback the server sends you. 0% removes it. */
public final class VelocityModule extends Module {
    public final SliderSetting horizontal = (SliderSetting) add(new SliderSetting("Horizontal %", "", 0, 0, 100, 5));
    public final SliderSetting vertical = (SliderSetting) add(new SliderSetting("Vertical %", "", 0, 0, 100, 5));
    public final Setting<Boolean> explosions = add(new Setting<>("Explosions", "", true));

    public VelocityModule() {
        super("Velocity", "Reduce knockback", Category.COMBAT);
    }

    public Vec3d scale(Vec3d before, Vec3d after) {
        double h = horizontal.get() / 100.0, v = vertical.get() / 100.0;
        return new Vec3d(before.x + (after.x - before.x) * h, before.y + (after.y - before.y) * v,
                before.z + (after.z - before.z) * h);
    }
}
