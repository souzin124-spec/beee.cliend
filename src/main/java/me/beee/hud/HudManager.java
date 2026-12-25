package me.beee.hud;

import java.util.ArrayList;
import java.util.List;
import me.beee.module.Module;
import me.beee.module.ModuleManager;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.Identifier;

public final class HudManager {
    private static final List<HudWidget> WIDGETS = List.of(
            new InventoryWidget(),
            new TotemWidget(),
            new ArmorWidget(),
            new TextWidget("FPS", "Frames per second", 0.01f, 0.02f,
                    (mc, p) -> List.of("FPS " + mc.getCurrentFps())),
            new TextWidget("Ping", "Server latency", 0.01f, 0.07f, (mc, p) -> List.of("Ping " + ping(mc) + " ms")),
            new TextWidget("Coordinates", "Your position", 0.01f, 0.12f, (mc, p) -> mc.player == null ? List.of()
                    : List.of(String.format("XYZ %.1f %.1f %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ()))),
            new EffectsWidget(),
            new TextWidget("Module List", "Enabled modules and keybinds", 0.82f, 0.02f, HudManager::moduleLines));

    private HudManager() {
    }

    public static List<HudWidget> widgets() {
        return WIDGETS;
    }

    public static void register() {
        HudElementRegistry.addLast(Identifier.of("beee", "hud"), (context, tickCounter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.options.hudHidden || mc.currentScreen instanceof HudEditorScreen) return;
            for (HudWidget w : WIDGETS) {
                if (w.module().isToggled()) w.render(context, mc, false);
            }
        });
    }

    private static int ping(MinecraftClient mc) {
        if (mc.player == null || mc.getNetworkHandler() == null) return 0;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? 0 : e.getLatency();
    }

    private static List<String> moduleLines(MinecraftClient mc, boolean preview) {
        List<String> out = new ArrayList<>();
        for (Module m : ModuleManager.getModules()) {
            if (!m.isToggled() && m.getKeybind().isEmpty()) continue;
            String key = m.getKeybind().isEmpty() ? "" : " [" + m.getKeybind().getDisplay() + "]";
            out.add(m.getName() + key + (m.isToggled() ? "" : " (off)"));
        }
        if (out.isEmpty() && preview) out.add("Module list");
        return out;
    }
}
