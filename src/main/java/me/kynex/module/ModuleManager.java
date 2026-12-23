package me.kynex.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import me.kynex.api.Category;

/**
 * Central module registry. GUI reads from here.
 * Add modules in {@link #init()} or call {@link #register(Module)} later.
 */
public final class ModuleManager {
    private static final List<Module> MODULES = new ArrayList<>();

    private ModuleManager() {
    }

    public static void init() {
        MODULES.clear();
        // --- register modules here
        register(new ExampleModule());
        // add more: register(new YourModule());
    }

    public static void register(Module module) {
        if (module != null && !MODULES.contains(module)) {
            MODULES.add(module);
        }
    }

    public static List<Module> getModules() {
        return Collections.unmodifiableList(MODULES);
    }

    public static List<Module> getByCategory(Category category) {
        List<Module> out = new ArrayList<>();
        for (Module m : MODULES) {
            if (m.getCategory() == category) out.add(m);
        }
        return out;
    }

    public static Module getByName(String name) {
        for (Module m : MODULES) {
            if (m.getName().equalsIgnoreCase(name)) return m;
        }
        return null;
    }
}
