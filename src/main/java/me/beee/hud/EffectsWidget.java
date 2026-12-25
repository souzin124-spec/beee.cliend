package me.beee.hud;

import java.util.ArrayList;
import java.util.List;
import me.beee.gui.BeeeDraw;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

final class EffectsWidget extends HudWidget {
    EffectsWidget() {
        super("Active Effects", "Potion effects and time left", 0.82f, 0.2f);
    }

    private static List<StatusEffectInstance> effects(MinecraftClient mc, boolean preview) {
        List<StatusEffectInstance> out = new ArrayList<>(mc.player.getStatusEffects());
        if (out.isEmpty() && preview) out.add(new StatusEffectInstance(StatusEffects.SPEED, 1800));
        return out;
    }

    private static String label(StatusEffectInstance e) {
        String name = e.getEffectType().value().getName().getString();
        if (e.getAmplifier() > 0) name += " " + (e.getAmplifier() + 1);
        int s = e.getDuration() / 20;
        return name + "  " + (e.isInfinite() ? "∞" : s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60);
    }

    @Override
    public int width(MinecraftClient mc, boolean preview) {
        int max = 0;
        for (StatusEffectInstance e : effects(mc, preview)) max = Math.max(max, BeeeDraw.w(label(e)));
        return max == 0 ? 0 : max + 26;
    }

    @Override public int height(MinecraftClient mc, boolean preview) { return effects(mc, preview).size() * 20; }

    @Override
    protected void draw(DrawContext c, MinecraftClient mc, boolean preview) {
        c.fill(0, 0, width(mc, preview), height(mc, preview), 0x70000000);
        int y = 0;
        for (StatusEffectInstance e : effects(mc, preview)) {
            c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(e.getEffectType()), 1, y + 1, 18, 18);
            c.drawTextWithShadow(mc.textRenderer, label(e), 22, y + 6, 0xFFFFFFFF);
            y += 20;
        }
    }
}
