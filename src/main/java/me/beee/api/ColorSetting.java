package me.beee.api;

/** A hue from 0 to 360; values above 360 mean white. */
public final class ColorSetting extends SliderSetting {
    public ColorSetting(String name, float defaultHue) {
        super(name, "", defaultHue, 0, 380, 1);
    }

    public int argb() {
        return argb(get());
    }

    public static int argb(float hue) {
        return hue > 360 ? 0xFFFFFFFF : java.awt.Color.HSBtoRGB(hue / 360f, 0.8f, 1f) | 0xFF000000;
    }
}
