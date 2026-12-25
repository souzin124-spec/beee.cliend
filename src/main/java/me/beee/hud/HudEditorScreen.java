package me.beee.hud;

import java.util.ArrayList;
import java.util.List;
import me.beee.gui.BeeeDraw;
import me.beee.gui.BeeeTheme;
import me.beee.module.ConfigManager;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Touch-friendly layout editor. Tap an element to select it, drag it (or drag empty space)
 * to move it, and use the buttons to resize. Mouse corner-drag and scroll still work.
 */
public final class HudEditorScreen extends Screen {
    private static final int HANDLE = 12, BW = 40, BH = 18, GAP = 2, PAD = 4, SNAP = 4;

    private record Button(int x, int y, String label, Runnable action) {
    }

    private final Screen parent;
    private final List<Button> buttons = new ArrayList<>();
    private HudWidget selected = HudManager.widgets().get(0);
    private boolean dragging, resizing, barOnTop;
    private double startX, startY;
    private int originX, originY;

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
            int color = w == selected ? BeeeTheme.a() : 0xFF777777;
            BeeeDraw.ring(c, b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, 0, color);
            if (w == selected) c.fill(b[0] + b[2] - 6, b[1] + b[3] - 6, b[0] + b[2] + 2, b[1] + b[3] + 2, color);
        }
        buttons.clear();
        if (dragging || resizing) { // toolbar out of the way; show snap guides
            int[] b = selected.bounds(client, true);
            if (Math.abs(b[0] + b[2] / 2 - width / 2) <= 1) c.fill(width / 2, 0, width / 2 + 1, height, 0x80FFFFFF);
            if (Math.abs(b[1] + b[3] / 2 - height / 2) <= 1) c.fill(0, height / 2, width, height / 2 + 1, 0x80FFFFFF);
            return;
        }
        toolbar(c);
    }

    private void toolbar(DrawContext c) {
        int[] b = selected.bounds(client, true);
        barOnTop = b[1] + b[3] / 2 > height * 0.6;
        int top = barOnTop ? 4 : height - 2 * (BH + GAP) - 16;
        int rowW = 6 * BW + 5 * GAP;
        int x = (width - rowW) / 2;
        c.fill(x - 4, top - 2, x + rowW + 4, top + 2 * (BH + GAP) + 13, 0xC0101014);
        BeeeDraw.textC(c, selected.module().getName() + (selected.module().isToggled() ? "" : " (hidden)"),
                width / 2, top + 1, 0xFFFFFF55);

        int y = top + 12;
        add(x, y, "<", () -> cycle(-1));
        add(x + (BW + GAP), y, ">", () -> cycle(1));
        add(x + 2 * (BW + GAP), y, selected.module().isToggled() ? "Hide" : "Show", () -> selected.module().toggle());
        add(x + 3 * (BW + GAP), y, "Reset", () -> selected.reset());
        add(x + 4 * (BW + GAP), y, "Done", this::close);
        y += BH + GAP;
        add(x, y, "Size -", () -> scale(1 / 1.1f, 1 / 1.1f));
        add(x + (BW + GAP), y, "Size +", () -> scale(1.1f, 1.1f));
        add(x + 2 * (BW + GAP), y, "Wide -", () -> scale(1 / 1.1f, 1));
        add(x + 3 * (BW + GAP), y, "Wide +", () -> scale(1.1f, 1));
        add(x + 4 * (BW + GAP), y, "Tall -", () -> scale(1, 1 / 1.1f));
        add(x + 5 * (BW + GAP), y, "Tall +", () -> scale(1, 1.1f));

        for (Button btn : buttons) {
            c.fill(btn.x(), btn.y(), btn.x() + BW, btn.y() + BH, BeeeTheme.field());
            BeeeDraw.textC(c, btn.label(), btn.x() + BW / 2, btn.y() + 5, BeeeTheme.text());
        }
    }

    private void add(int x, int y, String label, Runnable action) {
        buttons.add(new Button(x, y, label, action));
    }

    private void cycle(int dir) {
        List<HudWidget> list = HudManager.widgets();
        selected = list.get(Math.floorMod(list.indexOf(selected) + dir, list.size()));
    }

    private void scale(float fx, float fy) {
        selected.sx = HudWidget.clampScale(selected.sx * fx);
        selected.sy = HudWidget.clampScale(selected.sy * fy);
    }

    private boolean inside(HudWidget w, double x, double y) {
        int[] b = w.bounds(client, true);
        return x >= b[0] - PAD && x < b[0] + b[2] + PAD && y >= b[1] - PAD && y < b[1] + b[3] + PAD;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        for (Button btn : buttons) {
            if (mx >= btn.x() && mx < btn.x() + BW && my >= btn.y() && my < btn.y() + BH) {
                btn.action().run();
                return true;
            }
        }
        int[] b = selected.bounds(client, true);
        resizing = Math.abs(mx - (b[0] + b[2])) <= HANDLE / 2 && Math.abs(my - (b[1] + b[3])) <= HANDLE / 2;
        if (!resizing && !inside(selected, mx, my)) {
            // Select what was tapped; on empty space keep the selection and drag it from afar.
            var list = HudManager.widgets();
            for (int i = list.size() - 1; i >= 0; i--) {
                if (inside(list.get(i), mx, my)) {
                    selected = list.get(i);
                    b = selected.bounds(client, true);
                    break;
                }
            }
        }
        startX = mx;
        startY = my;
        originX = b[0];
        originY = b[1];
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (!dragging && !resizing && Math.abs(click.x() - startX) + Math.abs(click.y() - startY) < 3) return true;
        int[] b = selected.bounds(client, true);
        if (resizing) {
            float nx = (float) (click.x() - originX) / selected.width(client, true);
            float ny = (float) (click.y() - originY) / selected.height(client, true);
            if (click.hasShift()) nx = ny = Math.max(nx, ny);
            selected.sx = HudWidget.clampScale(nx);
            selected.sy = HudWidget.clampScale(ny);
            selected.x = originX / (float) width;
            selected.y = originY / (float) height;
        } else {
            dragging = true;
            int nx = snap((int) (originX + click.x() - startX), b[2], width);
            int ny = snap((int) (originY + click.y() - startY), b[3], height);
            selected.x = nx / (float) width;
            selected.y = ny / (float) height;
        }
        return true;
    }

    /** Clamp to the screen and stick to edges and the centre line. */
    private static int snap(int pos, int size, int screen) {
        if (pos <= SNAP) return 0;
        if (pos >= screen - size - SNAP) return Math.max(0, screen - size);
        if (Math.abs(pos + size / 2 - screen / 2) <= SNAP) return screen / 2 - size / 2;
        return pos;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = resizing = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (v == 0) return false;
        float f = v > 0 ? 1.1f : 1 / 1.1f;
        scale(f, f);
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
