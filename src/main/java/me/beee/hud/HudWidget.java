package me.beee.hud;

import me.beee.api.Category;
import me.beee.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** A movable HUD element. Position is a fraction of the screen so it survives resizing. */
public abstract class HudWidget {
    private final Module module;
    private final float defX, defY;
    public float x, y, sx = 1, sy = 1;

    protected HudWidget(String name, String description, float x, float y) {
        this.module = new Module(name, description, Category.HUD);
        this.x = this.defX = x;
        this.y = this.defY = y;
    }

    public Module module() { return module; }

    public static float clampScale(float s) {
        return Float.isFinite(s) ? Math.max(0.4f, Math.min(4f, s)) : 1;
    }

    public void reset() {
        x = defX;
        y = defY;
        sx = sy = 1;
    }

    /** Unscaled size. In preview (editor) mode widgets use sample data if they are empty. */
    public abstract int width(MinecraftClient mc, boolean preview);
    public abstract int height(MinecraftClient mc, boolean preview);
    protected abstract void draw(DrawContext c, MinecraftClient mc, boolean preview);

    /** Screen rectangle {x, y, w, h}, kept on screen. */
    public int[] bounds(MinecraftClient mc, boolean preview) {
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        int w = Math.round(width(mc, preview) * sx), h = Math.round(height(mc, preview) * sy);
        int px = Math.max(0, Math.min(Math.round(x * sw), sw - w));
        int py = Math.max(0, Math.min(Math.round(y * sh), sh - h));
        return new int[]{px, py, w, h};
    }

    public void render(DrawContext c, MinecraftClient mc, boolean preview) {
        if (mc.player == null || width(mc, preview) <= 0 || height(mc, preview) <= 0) return;
        int[] b = bounds(mc, preview);
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(b[0], b[1]);
        c.getMatrices().scale(sx, sy);
        draw(c, mc, preview);
        c.getMatrices().popMatrix();
    }
}
