package me.beee.module;

import java.util.List;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import net.minecraft.client.MinecraftClient;

/** Client-side visuals only: nothing here changes what the server sees. */
public final class AnimationsModule extends Module {
    public final Setting<Boolean> slowSwing = add(new Setting<>("Slow mining", "Slower swing animation", false));
    public final SliderSetting slowness = (SliderSetting) add(new SliderSetting("Swing slowness", "", 2, 1, 5, 0.5f));
    public final Setting<Boolean> spin = add(new Setting<>("Spinning skin", "", false));
    public final SliderSetting spinSpeed = (SliderSetting) add(new SliderSetting("Spin speed", "Degrees per second", 180, -720, 720, 10));
    public final ChoiceSetting color = (ChoiceSetting) add(new ChoiceSetting("Skin color", "", "Off",
            () -> List.of("Off", "Rainbow", "Red", "Green", "Blue", "Purple", "Gold")));
    public final ChoiceSetting elytra = (ChoiceSetting) add(new ChoiceSetting("Elytra", "", "Vanilla",
            () -> List.of("Vanilla", "Flap", "Wave", "Wide", "Folded")));
    public final SliderSetting elytraSpeed = (SliderSetting) add(new SliderSetting("Elytra speed", "", 1, 0.2f, 4, 0.1f));

    public AnimationsModule() {
        super("Animations", "Swing, skin and elytra animations", Category.HUD);
    }

    public boolean isSelf(int entityId) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && mc.player.getId() == entityId;
    }

    public int tint() {
        return switch (color.get()) {
            case "Rainbow" -> java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 4000) / 4000f, 0.7f, 1f) | 0xFF000000;
            case "Red" -> 0xFFFF5555;
            case "Green" -> 0xFF55FF55;
            case "Blue" -> 0xFF5599FF;
            case "Purple" -> 0xFFBB66FF;
            case "Gold" -> 0xFFFFCC33;
            default -> -1;
        };
    }

    /** Seconds, wrapped so float precision stays good. */
    public static float time() {
        return (System.currentTimeMillis() % 3_600_000L) / 1000f;
    }
}
