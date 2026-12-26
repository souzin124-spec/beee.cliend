package me.beee.player;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;

public final class NametagsModule extends Module {
    public final Setting<Boolean> players = add(new Setting<>("Players", "", true));
    public final Setting<Boolean> items = add(new Setting<>("Items", "", true));
    public final SliderSetting playerSize = (SliderSetting) add(new SliderSetting("Player size", "", 1, 0.5f, 3, 0.1f));
    public final Setting<Boolean> gear = add(new Setting<>("Armor and hands", "", true));
    public final SliderSetting range = (SliderSetting) add(new SliderSetting("Range", "Blocks", 64, 8, 256, 8));

    public NametagsModule() {
        super("Nametags", "Player and item tags", Category.PLAYER);
    }
}
