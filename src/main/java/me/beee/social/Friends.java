package me.beee.social;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import me.beee.module.ConfigManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

/** Friends are never targeted by combat modules. Saved in beee/friends.json. */
public final class Friends {
    private static final Set<String> NAMES = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    private Friends() {
    }

    public static List<String> list() {
        return List.copyOf(NAMES);
    }

    public static boolean is(String name) {
        return NAMES.contains(name);
    }

    public static boolean is(Entity e) {
        return e instanceof PlayerEntity p && is(p.getName().getString());
    }

    /** Returns false for names Minecraft would not allow. */
    public static boolean add(String name) {
        String n = name.trim();
        if (!n.toLowerCase(Locale.ROOT).matches("[a-z0-9_]{1,16}")) return false;
        NAMES.add(n);
        save();
        return true;
    }

    public static void remove(String name) {
        NAMES.remove(name);
        save();
    }

    private static Path file() {
        return ConfigManager.dir().resolve("friends.json");
    }

    private static void save() {
        try {
            Files.createDirectories(ConfigManager.dir());
            Files.writeString(file(), new Gson().toJson(NAMES));
        } catch (IOException e) {
            System.err.println("[beee] could not save friends: " + e);
        }
    }

    public static void load() {
        if (!Files.isRegularFile(file())) return;
        try {
            String[] names = new Gson().fromJson(Files.readString(file()), String[].class);
            if (names != null) NAMES.addAll(List.of(names));
        } catch (Exception e) {
            System.err.println("[beee] could not load friends: " + e);
        }
    }
}
