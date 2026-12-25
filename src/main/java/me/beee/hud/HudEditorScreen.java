package me.beee.hud;

import me.beee.gui.BeeeDraw;
import me.beee.gui.BeeeTheme;
import me.beee.module.ConfigManager;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Drag to move, drag the corner to resize, scroll to scale, right-click to show or hide. */
public final class HudEditorScreen extends Screen {
    private static final int HANDLE = 7;
    private final Screen parent;
    private HudWidget active;
    private boolean resizing;
    private double offX, offY;

    public HudEditorScreen(Screen parent) {
        super(Text.literal("Beee Hub Editor"));
        this.parent = parent;
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0x40000000); // keep the game visible, no blur
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        for (HudWidget w : HudManager.widgets()) {
            w.render(c, client, true);
            int[] b = w.bounds(client, true);
            boolean on = w.module().isToggled();
            if (!on) c.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], 0xA0000000);
            BeeeDraw.ring(c, b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, 0, on ? BeeeTheme.a() : 0xFF777777);
            c.fill(b[0] + b[2] - HANDLE, b[1] + b[3] - HANDLE, b[0] + b[2], b[1] + b[3], on ? BeeeTheme.a() : 0xFF777777);
            if (!on || inside(b, mx, my)) BeeeDraw.text(c, w.module().getName(), b[0] + 2, b[1] + 2, 0xFFFFFF55);
        }
        BeeeDraw.textC(c, "Drag: move   Corner: resize (Shift keeps ratio)", width / 2, height / 2 - 12, 0xFFFFFFFF);
        BeeeDraw.textC(c, "Scroll: scale   Right-click: on/off   Middle: reset   Esc: save", width / 2, height / 2, 0xFFFFFFFF);
    }

    private static boolean inside(int[] b, double x, double y) {
        return x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3];
    }

    private HudWidget at(double x, double y) {
        var list = HudManager.widgets();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (inside(list.get(i).bounds(client, true), x, y)) return list.get(i);
        }
        return null;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        HudWidget w = at(click.x(), click.y());
        if (w == null) return false;
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            w.module().toggle();
        } else if (click.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            w.reset();
        } else {
            int[] b = w.bounds(client, true);
            active = w;
            resizing = click.x() >= b[0] + b[2] - HANDLE && click.y() >= b[1] + b[3] - HANDLE;
            offX = click.x() - b[0];
            offY = click.y() - b[1];
            // Pin the stored position to what is on screen before editing.
            w.x = b[0] / (float) width;
            w.y = b[1] / (float) height;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (active == null) return false;
        if (resizing) {
            int[] b = active.bounds(client, true);
            float nx = (float) (click.x() - b[0]) / active.width(client, true);
            float ny = (float) (click.y() - b[1]) / active.height(client, true);
            if (click.hasShift()) nx = ny = Math.max(nx, ny);
            active.sx = HudWidget.clampScale(nx);
            active.sy = HudWidget.clampScale(ny);
        } else {
            int[] b = active.bounds(client, true);
            active.x = (float) (Math.max(0, Math.min(click.x() - offX, width - b[2])) / width);
            active.y = (float) (Math.max(0, Math.min(click.y() - offY, height - b[3])) / height);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        active = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        HudWidget w = at(mx, my);
        if (w == null || v == 0) return false;
        float f = v > 0 ? 1.1f : 1 / 1.1f;
        w.sx = HudWidget.clampScale(w.sx * f);
        w.sy = HudWidget.clampScale(w.sy * f);
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void removed() {
        ConfigManager.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
