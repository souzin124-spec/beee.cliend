package me.beee.gui;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import me.beee.module.ConfigManager;

/** Where you were in the menu, kept in beee/ui.json so it survives restarts. */
final class UiState {
    String view = "CATEGORY";
    String category = "HUD";
    String filter = "ALL";
    float scroll;
    List<String> expanded = new ArrayList<>();

    private static UiState current;

    private static Path file() {
        return ConfigManager.dir().resolve("ui.json");
    }

    static UiState get() {
        if (current == null) {
            try {
                if (Files.isRegularFile(file())) {
                    current = new Gson().fromJson(Files.readString(file()), UiState.class);
                }
            } catch (Exception e) {
                System.err.println("[beee] could not load menu state: " + e);
            }
            if (current == null) current = new UiState();
        }
        return current;
    }

    void save() {
        try {
            Files.createDirectories(ConfigManager.dir());
            Files.writeString(file(), new Gson().toJson(this));
        } catch (IOException e) {
            System.err.println("[beee] could not save menu state: " + e);
        }
    }
}
