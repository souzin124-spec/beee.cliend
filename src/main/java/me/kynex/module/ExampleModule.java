package me.kynex.module;

import me.kynex.api.Category;
import me.kynex.api.Setting;

/**
 * Example module so the list is not completely empty while testing.
 * Delete or keep as reference when you add your own.
 */
public final class ExampleModule extends Module {
    public final Setting<Boolean> demo = add(new Setting<>("Demo Toggle", "Example boolean setting", true));

    public ExampleModule() {
        super("Example", "Sample module — replace with your own", Category.CLIENT);
    }

    @Override
    public void onEnable() {
        // your logic
    }

    @Override
    public void onDisable() {
        // your logic
    }
}
