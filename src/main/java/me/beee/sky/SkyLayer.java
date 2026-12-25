package me.beee.sky;

import java.util.Properties;
import net.minecraft.util.Identifier;

/** One sky layer. Times are day ticks; fadeIn1 < 0 means always visible. */
public record SkyLayer(Identifier texture, int fadeIn1, int fadeIn2, int fadeOut1, int fadeOut2,
                       boolean rotate, float speed, float ax, float ay, float az) {

    static SkyLayer parse(Identifier id, Properties p) {
        int in1 = ticks(p.getProperty("startFadeIn"));
        int in2 = ticks(p.getProperty("endFadeIn"));
        int out2 = ticks(p.getProperty("endFadeOut"));
        int out1 = ticks(p.getProperty("startFadeOut"));
        if (in1 < 0 || in2 < 0 || out2 < 0) in1 = -1;
        else if (out1 < 0) out1 = Math.floorMod(out2 - Math.floorMod(in2 - in1, 24000), 24000);
        float speed = 1;
        float[] axis = {0, 0, 1};
        try {
            speed = Float.parseFloat(p.getProperty("speed", "1").trim());
            String[] a = p.getProperty("axis", "0 0 1").trim().split("\\s+");
            if (a.length == 3) axis = new float[]{Float.parseFloat(a[0]), Float.parseFloat(a[1]), Float.parseFloat(a[2])};
        } catch (NumberFormatException ignored) {
        }
        if (axis[0] == 0 && axis[1] == 0 && axis[2] == 0) axis[2] = 1;
        return new SkyLayer(id, in1, in2, out1, out2,
                Boolean.parseBoolean(p.getProperty("rotate", "true").trim()), speed, axis[0], axis[1], axis[2]);
    }

    /** "hh:mm" to day ticks, or -1. */
    private static int ticks(String s) {
        if (s == null) return -1;
        try {
            String[] t = s.trim().split(":");
            int h = Integer.parseInt(t[0]), m = Integer.parseInt(t[1]);
            return Math.floorMod((h - 6) * 1000 + m * 1000 / 60, 24000);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    public float alpha(int time) {
        if (fadeIn1 < 0) return 1;
        int t = Math.floorMod(time - fadeIn1, 24000);
        int in = Math.floorMod(fadeIn2 - fadeIn1, 24000);
        int out1 = Math.floorMod(fadeOut1 - fadeIn1, 24000);
        int out2 = Math.floorMod(fadeOut2 - fadeIn1, 24000);
        if (t < in) return t / (float) in;
        if (t <= out1) return 1;
        if (t < out2) return (out2 - t) / (float) (out2 - out1);
        return 0;
    }
}
