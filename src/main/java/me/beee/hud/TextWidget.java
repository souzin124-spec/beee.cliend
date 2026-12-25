package me.beee.hud;

import java.util.List;
import java.util.function.BiFunction;
import me.beee.gui.BeeeDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** A widget made of text lines. */
final class TextWidget extends HudWidget {
    private final BiFunction<MinecraftClient, Boolean, List<String>> lines;

    TextWidget(String name, String description, float x, float y,
               BiFunction<MinecraftClient, Boolean, List<String>> lines) {
        super(name, description, x, y);
        this.lines = lines;
    }

    @Override
    public int width(MinecraftClient mc, boolean preview) {
        int max = 0;
        for (String s : lines.apply(mc, preview)) max = Math.max(max, BeeeDraw.w(s));
        return max == 0 ? 0 : max + 6;
    }

    @Override
    public int height(MinecraftClient mc, boolean preview) {
        int n = lines.apply(mc, preview).size();
        return n == 0 ? 0 : n * 10 + 3;
    }

    @Override
    protected void draw(DrawContext c, MinecraftClient mc, boolean preview) {
        c.fill(0, 0, width(mc, preview), height(mc, preview), 0x70000000);
        int y = 3;
        for (String s : lines.apply(mc, preview)) {
            c.drawTextWithShadow(mc.textRenderer, s, 3, y, 0xFFFFFFFF);
            y += 10;
        }
    }
}
