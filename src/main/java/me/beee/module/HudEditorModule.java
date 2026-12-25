package me.beee.module;

import me.beee.api.ActionSetting;
import me.beee.api.Category;
import me.beee.hud.HudEditorScreen;
import net.minecraft.client.MinecraftClient;

public final class HudEditorModule extends Module {
    public HudEditorModule() {
        super("Hub Editor", "Drag and resize your HUD", Category.HUD);
        add(new ActionSetting("Edit layout", "", () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.setScreen(new HudEditorScreen(mc.currentScreen));
        }));
    }

    /** Toggling this module (switch or keybind) is just a shortcut into the editor. */
    @Override
    public void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        disable();
        if (mc.world != null) mc.setScreen(new HudEditorScreen(mc.currentScreen));
    }
}
