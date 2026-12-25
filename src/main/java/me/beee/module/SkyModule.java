package me.beee.module;

import me.beee.api.ActionSetting;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.sky.SkyPackManager;

public final class SkyModule extends Module {
    public final ChoiceSetting pack = (ChoiceSetting) add(new ChoiceSetting("Pack", "Click to cycle",
            SkyPackManager.DEFAULT_NAME, SkyPackManager::list));
    public final SliderSetting opacity = (SliderSetting) add(new SliderSetting("Opacity", "", 100, 10, 100, 5));
    public final Setting<Boolean> rotate = add(new Setting<>("Rotate", "Turn with the time of day", true));

    public SkyModule() {
        super("Sky Overlay", "Custom sky from beee/skies", Category.HUD);
        add(new ActionSetting("Open folder", "", SkyPackManager::openFolder));
        add(new ActionSetting("Reload packs", "", SkyPackManager::reload));
        add(new ActionSetting("Get default", "Download the default pack", SkyPackManager::downloadDefault));
    }

    @Override
    public void onEnable() {
        if (!SkyPackManager.hasDefault()) SkyPackManager.downloadDefault();
    }

    @Override
    public void onDisable() {
        SkyPackManager.unload();
    }
}
