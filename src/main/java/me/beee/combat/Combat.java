package me.beee.combat;

import net.minecraft.client.MinecraftClient;

/** Owns the combat modules and decides the order in which they act. */
public final class Combat {
    public static final AimModule AIM = new AimModule();
    public static final CrystalAuraModule CRYSTAL = new CrystalAuraModule();
    public static final AnchorAuraModule ANCHOR = new AnchorAuraModule();
    public static final OffhandModule OFFHAND = new OffhandModule();
    public static final MainhandModule MAINHAND = new MainhandModule();

    private Combat() {
    }

    public static void tick(MinecraftClient mc) {
        if (mc.isPaused()) return;
        OFFHAND.tick(mc); // survival first
        MAINHAND.tick(mc);
        if (!ANCHOR.tick(mc)) CRYSTAL.tick(mc);
    }
}
