package me.beee.player;

import me.beee.api.Category;
import me.beee.api.ColorSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;

public final class PlayerEspModule extends Module {
    public final ColorSetting color = (ColorSetting) add(new ColorSetting("Color", 280));
    public final Setting<Boolean> tracers = add(new Setting<>("Tracers", "", true));
    public final SliderSetting range = (SliderSetting) add(new SliderSetting("Range", "Blocks", 128, 8, 256, 8));

    public PlayerEspModule() {
        super("Player ESP", "Player boxes through walls", Category.PLAYER);
    }
}
