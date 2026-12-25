package me.beee.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import me.beee.api.Category;
import me.beee.hud.HudManager;

/** Central module registry. The GUI reads from here. */
public final class ModuleManager {
    private static final List<Module> MODULES = new ArrayList<>();

    public static final SkyModule SKY = new SkyModule();
    public static final CustomHandModule HAND = new CustomHandModule();
    public static final AnimationsModule ANIMATIONS = new AnimationsModule();

    public static final WingsModule WINGS = new WingsModule();
    public static final HaloModule HALO = new HaloModule();

    private ModuleManager() {
    }

    public static void init() {
        MODULES.clear();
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
