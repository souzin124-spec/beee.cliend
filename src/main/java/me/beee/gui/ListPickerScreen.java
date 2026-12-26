package me.beee.gui;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import me.beee.api.ListSetting;
import me.beee.module.ConfigManager;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Searchable checklist: swipe to scroll, tap to tick. */
public final class ListPickerScreen extends Screen {
    private static final int ROW = 20, TOP = 46;

    private final Screen parent;
    private final ListSetting setting;
    private final StringBuilder search = new StringBuilder();
    private List<String> all, shown;
    private float scroll, startScroll;
    private double startY;
    private boolean moved, inList;

    public ListPickerScreen(Screen parent, ListSetting setting) {
        super(Text.literal(setting.getName()));
        this.parent = parent;
        this.setting = setting;
    }

    @Override
    protected void init() {
        all = setting.options.get();
        filter();
    }

    private void filter() {
        String q = search.toString().toLowerCase(Locale.ROOT);
        shown = all.stream().filter(id -> q.isEmpty() || id.contains(q)
                || setting.label.apply(id).toLowerCase(Locale.ROOT).contains(q)).toList();
        scroll = 0;
    }

    private int left() {
        return width / 2 - listWidth() / 2;
    }

    private int listWidth() {
        return Math.min(260, width - 16);
    }

    private float maxScroll() {
        return Math.max(0, shown.size() * ROW - (height - TOP - 4));
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0xC0000000);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        int x = left(), w = listWidth();
        BeeeDraw.textC(c, search.length() == 0 ? setting.getName() + " (type to search)" : "Search: " + search,
                width / 2, 8, 0xFFFFFFFF);
        button(c, x, "All");
        button(c, x + w / 3, "None");
        button(c, x + 2 * (w / 3), "Done");
        c.enableScissor(x, TOP, x + w, height - 4);
        Set<String> picked = setting.get();
        for (int i = Math.max(0, (int) scroll / ROW); i < shown.size(); i++) {
            int y = TOP + i * ROW - (int) scroll;
            if (y > height) break;
            String id = shown.get(i);
            boolean on = picked.contains(id);
            c.fill(x, y, x + w - 6, y + ROW - 1, on ? 0x8040A060 : 0x60202028);
            BeeeDraw.text(c, (on ? "[x] " : "[ ] ") + setting.label.apply(id), x + 5, y + 6, 0xFFFFFFFF);
        }
        c.disableScissor();
        if (maxScroll() > 0) {
            int area = height - TOP - 4;
            int bar = Math.max(16, area * area / (shown.size() * ROW));
            int by = TOP + (int) ((area - bar) * scroll / maxScroll());
            c.fill(x + w - 4, by, x + w, by + bar, BeeeTheme.a());
        }
    }

    private void button(DrawContext c, int x, String label) {
        int w = listWidth() / 3 - 3;
        c.fill(x, 22, x + w, 40, BeeeTheme.field());
        BeeeDraw.textC(c, label, x + w / 2, 27, BeeeTheme.text());
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int x = left(), third = listWidth() / 3;
        inList = my >= TOP;
        if (my >= 22 && my < 40 && mx >= x && mx < x + 3 * third) {
            int i = (int) (mx - x) / third;
            if (i == 0) setting.set(Set.copyOf(shown.size() == all.size() ? all : union()));
            else if (i == 1) setting.set(Set.of());
            else close();
        }
        startY = my;
        startScroll = scroll;
        moved = false;
        return true;
    }

    private List<String> union() {
        var set = new java.util.LinkedHashSet<>(setting.get());
        set.addAll(shown);
        return List.copyOf(set);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (Math.abs(click.y() - startY) > 4) moved = true;
        if (moved && inList) scroll = (float) Math.max(0, Math.min(maxScroll(), startScroll + startY - click.y()));
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (inList && !moved && click.x() >= left() && click.x() < left() + listWidth()) {
            int i = (int) ((click.y() - TOP + scroll) / ROW);
            if (i >= 0 && i < shown.size()) setting.toggle(shown.get(i));
        }
        inList = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll = (float) Math.max(0, Math.min(maxScroll(), scroll - v * 40));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_BACKSPACE && search.length() > 0) {
            search.setLength(search.length() - 1);
            filter();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (!input.isValidChar()) return false;
        search.append(input.asString());
        filter();
        return true;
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
