package me.beee.player;

import me.beee.api.Category;
import me.beee.mixin.SimpleOptionAccessor;
import me.beee.module.Module;
import net.minecraft.client.MinecraftClient;

/** Raises gamma past the slider limit and restores it when switched off. */
public final class FullbrightModule extends Module {
    private static final double BRIGHT = 16.0;
    private Double previous;

    public FullbrightModule() {
        super("Fullbright", "See in the dark", Category.PLAYER);
    }

    /** Applied on tick: options do not exist yet when the config is loaded. */
    public void tick(MinecraftClient mc) {
        if (!isToggled() || mc.options.getGamma().getValue() == BRIGHT) return;
        previous = mc.options.getGamma().getValue();
        set(mc, BRIGHT);
    }

    @Override
    public void onDisable() {
        if (previous != null) set(MinecraftClient.getInstance(), previous);
        previous = null;
    }

    @SuppressWarnings("unchecked")
    private static void set(MinecraftClient mc, double value) {
        ((SimpleOptionAccessor<Double>) (Object) mc.options.getGamma()).beee$setValue(value);
    }
}
