package me.beee.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import me.beee.api.Category;
import me.beee.auto.Auto;
import me.beee.combat.Combat;
import me.beee.hud.HudManager;
import me.beee.movement.CameraModule;
import me.beee.movement.FreecamModule;
import me.beee.movement.FreelookModule;
import me.beee.player.BlockEspModule;
import me.beee.player.EntityEspModule;
import me.beee.player.FakePlayerModule;
import me.beee.player.NametagsModule;
import me.beee.player.PlayerEspModule;
import me.beee.player.FullbrightModule;

/** Central module registry. The GUI reads from here. */
public final class ModuleManager {
    private static final List<Module> MODULES = new ArrayList<>();

    public static final SkyModule SKY = new SkyModule();
    public static final CustomHandModule HAND = new CustomHandModule();
    public static final AnimationsModule ANIMATIONS = new AnimationsModule();

    public static final WingsModule WINGS = new WingsModule();
    public static final HaloModule HALO = new HaloModule();

    public static final NametagsModule NAMETAGS = new NametagsModule();
    public static final PlayerEspModule PLAYER_ESP = new PlayerEspModule();
    public static final FakePlayerModule FAKE_PLAYER = new FakePlayerModule();
    public static final EntityEspModule PASSIVE_ESP = new EntityEspModule(false);
    public static final EntityEspModule HOSTILE_ESP = new EntityEspModule(true);
    public static final BlockEspModule BLOCK_ESP = new BlockEspModule();
    public static final FullbrightModule FULLBRIGHT = new FullbrightModule();

    public static final FreecamModule FREECAM = new FreecamModule();
    public static final FreelookModule FREELOOK = new FreelookModule();

    /** The camera module in control, or null. */
    public static CameraModule activeCamera() {
        return FREECAM.isToggled() ? FREECAM : FREELOOK.isToggled() ? FREELOOK : null;
    }

    private ModuleManager() {
    }

    public static void init() {
        MODULES.clear();
        register(Combat.AIM);
        register(Combat.CRYSTAL);
        register(Combat.ANCHOR);
        register(Combat.OFFHAND);
        register(Combat.MAINHAND);
        register(Combat.VELOCITY);
        register(Combat.MACE);
        register(Combat.SPEAR);
        register(FREECAM);
        register(FREELOOK);
        register(Auto.SCHEMATIC);
        register(Auto.ARENA);
        register(Auto.BUILD);
        register(Auto.EASY_PLACE);
        register(Auto.MINE);
        register(Auto.TOOL);
        register(Auto.CRAFTER);
        register(NAMETAGS);
        register(PLAYER_ESP);
        register(FAKE_PLAYER);
        register(PASSIVE_ESP);
        register(HOSTILE_ESP);
        register(BLOCK_ESP);
        register(FULLBRIGHT);
        register(WINGS);
        register(HALO);
        register(SKY);
        register(HAND);
        register(ANIMATIONS);
        register(new HudEditorModule());
        HudManager.widgets().forEach(w -> register(w.module()));
    }

    public static void register(Module module) {
        if (module != null && !MODULES.contains(module)) MODULES.add(module);
    }

    public static List<Module> getModules() {
        return Collections.unmodifiableList(MODULES);
    }

    public static List<Module> getByCategory(Category category) {
        return MODULES.stream().filter(m -> m.getCategory() == category).toList();
    }

    public static Module getByName(String name) {
        for (Module m : MODULES) {
            if (m.getName().equalsIgnoreCase(name)) return m;
        }
        return null;
    }
}
