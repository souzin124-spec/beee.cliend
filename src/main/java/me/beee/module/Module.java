package me.beee.module;

import java.util.ArrayList;
import java.util.List;
import me.beee.api.Category;
import me.beee.api.Keybind;
import me.beee.api.Setting;

/**
 * Base module. Add your own modules by extending this class and
 * registering them in ModuleManager.
 */
public class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting<?>> settings = new ArrayList<>();
    private final Keybind keybind = new Keybind(-1, false);
    private boolean toggled;
    private boolean drawn = true;

    public Module(String name, String description, Category category) {
        this.name = name;
        this.description = description == null ? "" : description;
        this.category = category;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public List<Setting<?>> getRegistry() {
        return settings;
    }

    public <T> Setting<T> add(Setting<T> setting) {
        settings.add(setting);
        return setting;
    }

    public Keybind getKeybind() {
        return keybind;
    }

    public boolean isToggled() {
        return toggled;
    }

    public void enable() {
        if (toggled) return;
        toggled = true;
        onEnable();
        onToggle();
    }

    public void disable() {
        if (!toggled) return;
        toggled = false;
        onDisable();
        onToggle();
    }

    public void toggle() {
        if (toggled) disable();
        else enable();
    }

    /** False for modules that should not be restored from a config. */
    public boolean persistent() {
        return true;
    }

    public void onEnable() {
    }

    public void onDisable() {
    }

    public void onToggle() {
    }

    public boolean isDrawn() {
        return drawn;
    }

    public void setDrawn(boolean drawn) {
        this.drawn = drawn;
    }

    public String getInfo() {
        return null;
    }
}
