package me.beee.module;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import me.beee.api.ActionSetting;
import me.beee.api.ChoiceSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.hud.HudManager;
import me.beee.hud.HudWidget;
import net.fabricmc.loader.api.FabricLoader;

/** Saves module states, keybinds, settings and HUD layout to beee/config.json. */
public final class ConfigManager {
    private ConfigManager() {
    }

    public static Path dir() {
        return FabricLoader.getInstance().getGameDir().resolve("beee");
    }

    public static void save() {
        write(dir().resolve("config.json"));
    }

    public static void load() {
        read(dir().resolve("config.json"));
    }

    private static Path profiles() {
        return dir().resolve("configs");
    }

    public static java.util.List<String> profileNames() {
        if (!Files.isDirectory(profiles())) return java.util.List.of();
        try (var files = Files.list(profiles())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5)).sorted().toList();
        } catch (IOException e) {
            return java.util.List.of();
        }
    }

    /** Keeps names to safe file characters. */
    private static Path profile(String name) {
        return profiles().resolve(name.replaceAll("[^A-Za-z0-9 _-]", "_") + ".json");
    }

    public static boolean saveProfile(String name) {
        return write(profile(name));
    }

    public static boolean loadProfile(String name) {
        boolean ok = read(profile(name));
        if (ok) save();
        return ok;
    }

    public static boolean deleteProfile(String name) {
        try {
            return Files.deleteIfExists(profile(name));
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean write(Path target) {
        JsonObject modules = new JsonObject();
        for (Module m : ModuleManager.getModules()) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.isToggled());
            o.addProperty("key", m.getKeybind().getKey());
            JsonObject s = new JsonObject();
            for (Setting<?> setting : m.getRegistry()) {
                if (setting instanceof ActionSetting) continue;
                Object v = setting.get();
                if (v instanceof Boolean b) s.addProperty(setting.getName(), b);
                else if (v instanceof Number n) s.addProperty(setting.getName(), n);
                else if (v instanceof java.util.Set<?> set) {
                    s.addProperty(setting.getName(), String.join(",", set.stream().map(String::valueOf).toList()));
                } else s.addProperty(setting.getName(), String.valueOf(v));
            }
            o.add("settings", s);
            modules.add(m.getName(), o);
        }
        JsonObject hud = new JsonObject();
        for (HudWidget w : HudManager.widgets()) {
            JsonObject o = new JsonObject();
            o.addProperty("x", w.x);
            o.addProperty("y", w.y);
            o.addProperty("sx", w.sx);
            o.addProperty("sy", w.sy);
            hud.add(w.module().getName(), o);
        }
        JsonObject root = new JsonObject();
        root.add("modules", modules);
        root.add("hud", hud);
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(root));
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            System.err.println("[beee] could not save config: " + e);
            return false;
        }
    }

    private static boolean read(Path file) {
        if (!Files.isRegularFile(file)) return false;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            JsonObject modules = root.getAsJsonObject("modules");
            for (Module m : ModuleManager.getModules()) {
                if (modules == null || !modules.has(m.getName())) continue;
                JsonObject o = modules.getAsJsonObject(m.getName());
                JsonObject s = o.getAsJsonObject("settings");
                for (Setting<?> setting : m.getRegistry()) {
                    if (s != null && s.has(setting.getName())) apply(setting, s, setting.getName());
                }
                m.getKeybind().set(o.get("key").getAsInt(), false);
                if (!m.persistent()) continue; // camera modules never start switched on
                if (o.get("enabled").getAsBoolean()) m.enable();
                else m.disable();
            }
            JsonObject hud = root.getAsJsonObject("hud");
            for (HudWidget w : HudManager.widgets()) {
                if (hud == null || !hud.has(w.module().getName())) continue;
                JsonObject o = hud.getAsJsonObject(w.module().getName());
                w.x = o.get("x").getAsFloat();
                w.y = o.get("y").getAsFloat();
                w.sx = HudWidget.clampScale(o.get("sx").getAsFloat());
                w.sy = HudWidget.clampScale(o.get("sy").getAsFloat());
            }
            return true;
        } catch (Exception e) {
            System.err.println("[beee] could not load config: " + e);
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static void apply(Setting<?> setting, JsonObject o, String key) {
        if (setting instanceof SliderSetting s) s.set(o.get(key).getAsFloat());
        else if (setting instanceof me.beee.api.ListSetting s) {
            String joined = o.get(key).getAsString();
            s.set(joined.isEmpty() ? java.util.Set.of() : java.util.Set.of(joined.split(",")));
        }
        else if (setting instanceof ChoiceSetting s) s.set(o.get(key).getAsString());
        else if (setting.get() instanceof Boolean) ((Setting<Boolean>) setting).set(o.get(key).getAsBoolean());
    }
}
