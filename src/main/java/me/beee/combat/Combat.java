package me.beee.combat;

import net.minecraft.client.MinecraftClient;

/** Owns the combat modules and decides the order in which they act. */
public final class Combat {
    public static final AimModule AIM = new AimModule();
    public static final CrystalAuraModule CRYSTAL = new CrystalAuraModule();
    public static final AnchorAuraModule ANCHOR = new AnchorAuraModule();
    public static final OffhandModule OFFHAND = new OffhandModule();
    public static final MainhandModule MAINHAND = new MainhandModule();

    public static final VelocityModule VELOCITY = new VelocityModule();
    public static final MaceSwapModule MACE = new MaceSwapModule();
    public static final SpearSwapModule SPEAR = new SpearSwapModule();

    private Combat() {
    }

    /** Mace wins when both swaps apply. */
    public static void beforeAttack(MinecraftClient mc) {
        if (!MACE.beforeAttack(mc)) SPEAR.beforeAttack(mc);
    }

    public static void tick(MinecraftClient mc) {
        if (mc.isPaused()) return;
        MACE.tick(mc);
        SPEAR.tick(mc);
        OFFHAND.tick(mc); // survival first
        MAINHAND.tick(mc);
        if (!ANCHOR.tick(mc)) CRYSTAL.tick(mc);
    }
}
