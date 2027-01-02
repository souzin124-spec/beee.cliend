package me.beee.auto;

import net.minecraft.client.MinecraftClient;

/** Owns the Automatic modules and their tick order. */
public final class Auto {
    public static final SchematicModule SCHEMATIC = new SchematicModule();
    public static final ArenaModule ARENA = new ArenaModule();
    public static final AutoBuildModule BUILD = new AutoBuildModule();
    public static final EasyPlaceModule EASY_PLACE = new EasyPlaceModule();
    public static final MineArenaModule MINE = new MineArenaModule();
    public static final AutoCrafterModule CRAFTER = new AutoCrafterModule();
    public static final AutoToolModule TOOL = new AutoToolModule();

    private Auto() {
    }

    public static void tick(MinecraftClient mc) {
        SCHEMATIC.tick(mc);
        TOOL.tick(mc);
        if (MINE.isToggled()) MINE.tick(mc); // mining and building never steer at once
        else if (!CRAFTER.tick(mc)) BUILD.tick(mc);
    }
}

