package me.beee;

import me.beee.gui.BeeeScreen;
import me.beee.cosmetic.CosmeticParticles;
import me.beee.cosmetic.CosmeticsFeature;
import me.beee.hud.HudManager;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import me.beee.module.ConfigManager;
import me.beee.module.Module;
import me.beee.module.ModuleManager;
import me.beee.sky.SkyRenderer;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public final class BeeeClient implements ClientModInitializer {
    private static KeyBinding openGui;

    // Yarn: create(...)  — không phải register(...)
    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("beee", "main"));

    private static final Set<Module> held = new HashSet<>();

    @Override
    public void onInitializeClient() {
        ModuleManager.init();
        ConfigManager.load();
        HudManager.register();
        SkyRenderer.register();
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> player) helper.register(new CosmeticsFeature(player));
        });

        openGui = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.beee.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openGui.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new BeeeScreen());
                }
            }
            pollKeybinds(client);
            CosmeticParticles.tick(client);
        });
    }

    /** Toggle on the press edge only, and never while a screen is open. */
    private static void pollKeybinds(net.minecraft.client.MinecraftClient client) {
        boolean changed = false;
        for (Module m : ModuleManager.getModules()) {
            int key = m.getKeybind().getKey();
            boolean down = key >= 0 && InputUtil.isKeyPressed(client.getWindow(), key);
            if (!down) {
                held.remove(m);
            } else if (held.add(m) && client.currentScreen == null) {
                m.toggle();
                changed = true;
            }
        }
        if (changed) ConfigManager.save();
    }
}
