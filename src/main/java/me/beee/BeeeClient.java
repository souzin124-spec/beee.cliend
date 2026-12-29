package me.beee;

import me.beee.account.AccountScreen;
import me.beee.gui.BeeeScreen;
import me.beee.auto.Auto;
import me.beee.auto.AutoOverlay;
import me.beee.combat.Combat;
import me.beee.cosmetic.CosmeticParticles;
import me.beee.cosmetic.CosmeticsFeature;
import me.beee.hud.HudManager;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import me.beee.module.ConfigManager;
import me.beee.module.Module;
import me.beee.module.ModuleManager;
import me.beee.social.Friends;
import me.beee.sky.SkyRenderer;
import me.beee.player.Overlay;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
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
    private static KeyBinding openGui, nextLayer, toggleMaterials;

    // Yarn: create(...)  — không phải register(...)
    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("beee", "main"));

    private static final Set<Module> held = new HashSet<>();

    @Override
    public void onInitializeClient() {
        ModuleManager.init();
        Friends.load();
        ConfigManager.load();
        HudElementRegistry.addLast(Identifier.of("beee", "overlay"),
                (context, ticks) -> Overlay.render(context, ticks.getTickProgress(false)));
        HudElementRegistry.addLast(Identifier.of("beee", "automation"),
                (context, ticks) -> AutoOverlay.render(context, ticks.getTickProgress(false)));
        HudManager.register(); // after the overlay, so HUD widgets sit on top
        ModuleManager.FAKE_PLAYER.registerEvents();
        SkyRenderer.register();
        AccountScreen.register();
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> player) helper.register(new CosmeticsFeature(player));
        });

        openGui = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.beee.menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_P,
                CATEGORY
        ));

        // Unbound by default: assign them in Options > Controls.
        nextLayer = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.beee.next_layer", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        toggleMaterials = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.beee.toggle_materials", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (nextLayer.wasPressed()) Auto.ARENA.nextLayer();
            while (toggleMaterials.wasPressed()) {
                Auto.SCHEMATIC.materialList.set(!Auto.SCHEMATIC.materialList.get());
                ConfigManager.save();
            }
            while (openGui.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new BeeeScreen());
                }
            }
            pollKeybinds(client);
            CosmeticParticles.tick(client);
            ModuleManager.FAKE_PLAYER.tick(client);
            ModuleManager.BLOCK_ESP.tick(client);
            ModuleManager.FULLBRIGHT.tick(client);
            Combat.tick(client);
            Auto.tick(client);
            ModuleManager.FREECAM.tick(client);
            ModuleManager.FREELOOK.tick(client);
        });
    }

    /** Toggle on the press edge only, and never while a screen is open. */
    private static void pollKeybinds(net.minecraft.client.MinecraftClient client) {
        boolean changed = false;
        for (Module m : ModuleManager.getModules()) {
            int key = m.getKeybind().getKey();
            boolean down = key >= 0 && InputUtil.isKeyPressed(client.getWindow(), key);
            if (!down) {
                if (held.remove(m) && m == ModuleManager.FREELOOK && ModuleManager.FREELOOK.hold.get()) m.disable();
            } else if (held.add(m) && client.currentScreen == null) {
                m.toggle();
                changed = true;
            }
        }
        if (changed) ConfigManager.save();
    }
}
