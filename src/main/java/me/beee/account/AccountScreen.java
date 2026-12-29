package me.beee.account;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import me.beee.module.ConfigManager;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

public final class AccountScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget name, clientId;
    private volatile String status = "";
    private volatile int attempt;

    private AccountScreen(Screen parent) {
        super(Text.literal("Account"));
        this.parent = parent;
    }

    /** Adds the button on the multiplayer screen, mirroring OpSec on the other side of the title. */
    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof MultiplayerScreen)) return;
            Screens.getButtons(screen).add(ButtonWidget
                    .builder(Text.literal("Account"), b -> client.setScreen(new AccountScreen(screen)))
                    .dimensions(width / 2 + 89, 7, 62, 18).build());
        });
    }

    private static Path idFile() {
        return ConfigManager.dir().resolve("msa_client_id.txt");
    }

    @Override
    protected void init() {
        int x = width / 2 - 100;
        String oldName = name == null ? client.getSession().getUsername() : name.getText();
        String oldId = clientId == null ? readId() : clientId.getText();

        name = new TextFieldWidget(textRenderer, x, 40, 200, 18, Text.literal("Username"));
        name.setMaxLength(16);
        name.setText(oldName);
        addDrawableChild(name);
        button("Use Offline", 62, this::useOffline);

        clientId = new TextFieldWidget(textRenderer, x, 102, 200, 18, Text.literal("Azure client ID"));
        clientId.setMaxLength(36);
        clientId.setText(oldId);
        addDrawableChild(clientId);
        button("Sign in with Microsoft", 124, this::useMicrosoft);

        button("Launcher account", 148, () -> {
            attempt++;
            AccountManager.restore();
            status = "Restored";
        });
        button("Back", 172, this::close);
    }

    private void button(String label, int y, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                .dimensions(width / 2 - 100, y, 200, 20).build());
    }

    private static String readId() {
        try {
            return Files.isRegularFile(idFile()) ? Files.readString(idFile()).trim() : "";
        } catch (IOException e) {
            return "";
        }
    }

    private void useOffline() {
        String value = name.getText().trim();
        if (!value.matches("[A-Za-z0-9_]{3,16}")) {
            status = "Name: 3-16 of A-Z, 0-9, _";
            return;
        }
        attempt++;
        AccountManager.offline(value);
        status = "Offline: " + value;
    }

    private void useMicrosoft() {
        String id = clientId.getText().trim();
        if (!id.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
            status = "Enter your Azure client ID";
            return;
        }
        try {
            Files.createDirectories(ConfigManager.dir());
            Files.writeString(idFile(), id);
        } catch (IOException e) {
            System.err.println("[beee] could not save client id: " + e);
        }
        int mine = ++attempt;
        MinecraftClient mc = client;
        status = "Connecting...";
        Thread thread = new Thread(() -> {
            try {
                MicrosoftAuth.Account account = MicrosoftAuth.login(id, code -> mc.execute(() -> {
                    if (mine != attempt) return;
                    status = "Code " + code + " (copied) at microsoft.com/link";
                    mc.keyboard.setClipboard(code);
                    Util.getOperatingSystem().open(URI.create("https://www.microsoft.com/link"));
                }), () -> mine != attempt);
                mc.execute(() -> {
                    if (mine != attempt || mc.world != null) return;
                    AccountManager.microsoft(account.name(), account.uuid(), account.token());
                    status = "Signed in: " + account.name();
                });
            } catch (Exception e) {
                if (mine == attempt) status = "Failed: " + e.getMessage();
            }
        }, "beee-msa");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        c.drawCenteredTextWithShadow(textRenderer, "Current: " + client.getSession().getUsername(),
                width / 2, 16, 0xFFFFFFFF);
        c.drawCenteredTextWithShadow(textRenderer, "Azure client ID", width / 2, 90, 0xFFAAAAAA);
        c.drawCenteredTextWithShadow(textRenderer, status, width / 2, 198, 0xFFFFFF55);
    }

    @Override
    public void close() {
        attempt++; // stops a pending sign-in
        client.setScreen(parent);
    }
}
