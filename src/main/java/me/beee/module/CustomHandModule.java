package me.beee.module;

import me.beee.api.Category;
import me.beee.api.SliderSetting;

/** First-person hand offset. 100 units = 1 block. The off hand mirrors X. */
public final class CustomHandModule extends Module {
    public final SliderSetting x = (SliderSetting) add(new SliderSetting("X", "Outward / inward", 0, -150, 150, 1));
    public final SliderSetting y = (SliderSetting) add(new SliderSetting("Y", "Up / down", 0, -150, 150, 1));
    public final SliderSetting z = (SliderSetting) add(new SliderSetting("Z", "Forward / back", 0, -150, 150, 1));

    public CustomHandModule() {
        super("Custom Hand", "Move your first-person hands", Category.HUD);
        add(new me.beee.api.ActionSetting("Reset position", "", () -> {
            x.set(0f);
            y.set(0f);
            z.set(0f);
        }));
    }
}
