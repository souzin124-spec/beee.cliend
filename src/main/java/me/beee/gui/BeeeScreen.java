package me.beee.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import me.beee.api.ActionSetting;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.ColorSetting;
import me.beee.api.ListSetting;
import me.beee.api.SliderSetting;
import me.beee.module.ConfigManager;
import me.beee.api.Keybind;
import me.beee.api.Setting;
import me.beee.module.Module;
import me.beee.module.ModuleManager;
import me.beee.social.Friends;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Beee Hub GUI — floating window, category sidebar / icon rail / top dock,
 * module cards with inline settings, search, pinned modules, theme popup.
 * Module list comes from ModuleManager (empty until you register modules).
 */
public final class BeeeScreen extends Screen {

    private enum View { CATEGORY, FRIENDS, CONFIGS }
    private enum Filter { ALL, ENABLED, PINNED }

    private interface Act { void run(int mx, int my, int btn); }
    private interface Drag { void run(int mx, int my); }

    private static final class Zone {
        final int x, y, w, h;
        final Act click;
        final Drag drag;
        Zone(int x, int y, int w, int h, Act click, Drag drag) {
            this.x = x; this.y = y; this.w = w; this.h = h;
            this.click = click; this.drag = drag;
        }
        boolean has(int mx, int my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static final class Nav {
        final String label;
        final String[] icon;
        final View view;
        final Category cat;
        Nav(String label, String[] icon, View view, Category cat) {
            this.label = label; this.icon = icon; this.view = view; this.cat = cat;
        }
    }

    private static final Category[] CATS = {
            Category.COMBAT, Category.MOVEMENT, Category.RENDER, Category.PLAYER,
            Category.EXPLOIT, Category.MISC, Category.CLIENT, Category.HUD, Category.AUTOMATIC
    };

    private View view = View.CATEGORY;
    private Category category = Category.HUD;
    private Filter filter = Filter.ALL;
    private final List<Nav> navs = new ArrayList<>();
    private final StringBuilder search = new StringBuilder();
    private final Set<Module> expanded = new HashSet<>();
    private final Map<Module, Float> anim = new HashMap<>();
    private Module bindingModule;
    private boolean themeOpen;

    private StringBuilder focusBuf;
    private Runnable focusCommit;
    private String status = "";

    private float scroll;
    private float scrollTarget;
    private int contentHeight;

    private int wx, wy, ww, wh, navW, cx0, cw0, vpX, vpY, vpW, vpH;
    private int cntAll, cntOn, cntPin;

    private final List<Zone> zones = new ArrayList<>();
    private int[] clip;
    private Zone dragZone;
    private Zone pressed;
    private int pressBtn, pressX, pressY;
    private boolean pressInViewport;
    private boolean scrollDragging;
    private int dragOffX, dragOffY;

    // Touch: a press in the list becomes a tap, a slider drag or a scroll once the finger moves.
    private enum Touch { NONE, PENDING, SCROLL, SLIDER, BAR }
    private Touch touch = Touch.NONE;
    private float touchScroll, velocity;
    private double lastDragY;
    private long lastDragNanos;
    private boolean windowDirty;
    private long lastNanos = System.nanoTime();
    private int curMx, curMy;

    public BeeeScreen() {
        super(Text.literal("Beee"));
        BeeeTheme.load();
        for (Category c : CATS) {
            navs.add(new Nav(c.getName(), iconFor(c), View.CATEGORY, c));
        }
        navs.add(new Nav("Friends", BeeeDraw.PEOPLE, View.FRIENDS, null));
        navs.add(new Nav("Configs", BeeeDraw.FOLDER, View.CONFIGS, null));
        restore();
    }

    private void restore() {
        UiState state = UiState.get();
        try {
            view = View.valueOf(state.view);
            category = Category.valueOf(state.category);
            filter = Filter.valueOf(state.filter);
        } catch (IllegalArgumentException | NullPointerException ignored) {
            // an edited or outdated file just means default position
        }
        for (Module m : allModules()) {
            if (state.expanded != null && state.expanded.contains(m.getName())) {
                expanded.add(m);
                anim.put(m, 1f); // full height at once, so the saved scroll position is valid
            }
        }
        scroll = scrollTarget = Math.max(0, state.scroll);
    }

    private void remember() {
        UiState state = UiState.get();
        state.view = view.name();
        state.category = category.name();
        state.filter = filter.name();
        state.scroll = scrollTarget;
        state.expanded = new ArrayList<>(expanded.stream().map(Module::getName).toList());
        state.save();
    }

    private static String[] iconFor(Category c) {
        return switch (c) {
            case COMBAT -> BeeeDraw.CROSSHAIR;
            case MOVEMENT -> BeeeDraw.MOVEMENT;
            case RENDER -> BeeeDraw.EYE;
            case PLAYER -> BeeeDraw.PERSON;
            case EXPLOIT -> BeeeDraw.BOLT;
            case MISC -> BeeeDraw.GRID;
            case CLIENT -> BeeeDraw.GEAR;
            case AUTOMATIC -> BeeeDraw.GRID;
            default -> BeeeDraw.MONITOR;
        };
    }

    private static int cText() { return BeeeTheme.text(); }
    private static int cSub() { return BeeeTheme.sub(); }
    private static int cCard() { return BeeeTheme.card(); }
    private static int cField() { return BeeeTheme.field(); }
    private static int cBorder() { return BeeeTheme.border(); }
    private static int cA() { return BeeeTheme.a(); }
    private static int cB() { return BeeeTheme.b(); }
    private static int cMid() { return BeeeDraw.mix(BeeeTheme.a(), BeeeTheme.b(), 0.5f); }

    private void zone(int x, int y, int w, int h, Act click) {
        zoneDrag(x, y, w, h, click, null);
    }

    private void zoneDrag(int x, int y, int w, int h, Act click, Drag drag) {
        if (clip != null) {
            int x1 = Math.max(x, clip[0]);
            int y1 = Math.max(y, clip[1]);
            int x2 = Math.min(x + w, clip[2]);
            int y2 = Math.min(y + h, clip[3]);
            if (x2 <= x1 || y2 <= y1) return;
            x = x1; y = y1; w = x2 - x1; h = y2 - y1;
        }
        zones.add(new Zone(x, y, w, h, click, drag));
    }

    private boolean hover(int x, int y, int w, int h) {
        return curMx >= x && curMx < x + w && curMy >= y && curMy < y + h
                && (clip == null || (curMx >= clip[0] && curMx < clip[2] && curMy >= clip[1] && curMy < clip[3]));
    }

    private List<Module> allModules() {
        return new ArrayList<>(ModuleManager.getModules());
    }

    private static boolean isPinned(Module m) {
        return BeeeTheme.pinned.contains(m.getName());
    }

    private int countCategory(Category c) {
        int n = 0;
        for (Module m : allModules()) if (m.getCategory() == c) n++;
        return n;
    }

    private int navCount(Nav n) {
        if (n.cat != null) return countCategory(n.cat);
        return 0;
    }

    private boolean hidden(Nav n) {
        return n.cat != null && countCategory(n.cat) == 0;
    }

    private float clampScroll(float v) {
        return Math.max(0, Math.min(Math.max(0, contentHeight - vpH), v));
    }

    private void toggleExpanded(Module m) {
        if (!expanded.remove(m)) expanded.add(m);
    }

    private void toggleModule(Module m) {
        m.toggle();
    }

    private void togglePin(Module m) {
        if (!BeeeTheme.pinned.remove(m.getName())) BeeeTheme.pinned.add(m.getName());
        BeeeTheme.save();
    }

    private void layoutWindow() {
        int maxW = Math.max(240, width - 8);
        int maxH = Math.max(180, height - 8);
        ww = Math.max(240, Math.min(BeeeTheme.winW, maxW));
        wh = Math.max(180, Math.min(BeeeTheme.winH, maxH));
        int dock = BeeeTheme.layout == 2 ? 32 : 0;
        if (BeeeTheme.winX < 0 || BeeeTheme.winY < 0) {
            BeeeTheme.winX = (width - ww) / 2;
            BeeeTheme.winY = Math.max(dock + 4, (height - wh) / 2);
        }
        wx = Math.max(0, Math.min(BeeeTheme.winX, Math.max(0, width - ww)));
        wy = Math.max(dock + 2, Math.min(BeeeTheme.winY, Math.max(dock + 2, height - wh)));
        navW = BeeeTheme.layout == 0 ? 112 : BeeeTheme.layout == 1 ? 30 : 0;
        cx0 = wx + navW;
        cw0 = ww - navW;
        vpX = cx0 + 8;
        vpY = wy + 50;
        vpW = cw0 - 16;
        vpH = wh - 50 - 14;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        curMx = mx;
        curMy = my;
        zones.clear();
        clip = null;

        c.fill(0, 0, width, height, 0x70000000);
        layoutWindow();

        if (touch == Touch.NONE && Math.abs(velocity) > 5f) { // fling
            scrollTarget = clampScroll(scrollTarget + velocity * dt);
            scroll = scrollTarget;
            velocity *= (float) Math.exp(-4f * dt);
        }
        scroll += (scrollTarget - scroll) * Math.min(1f, dt * 16f);
        if (Math.abs(scrollTarget - scroll) < 0.3f) scroll = scrollTarget;

        zoneDrag(wx, wy, ww, 36, (x, y, b) -> {
            dragOffX = x - wx;
            dragOffY = y - wy;
        }, (x, y) -> {
            BeeeTheme.winX = x - dragOffX;
            BeeeTheme.winY = y - dragOffY;
            windowDirty = true;
        });

        List<Module> base = baseList();
        cntAll = base.size();
        cntOn = 0;
        cntPin = 0;
        for (Module m : base) {
            if (m.isToggled()) cntOn++;
            if (isPinned(m)) cntPin++;
        }

        drawWindowBody(c);
        drawNav(c);
        drawHeader(c);

        if (view == View.CATEGORY) drawModules(c, base, dt);
        else if (view == View.FRIENDS) drawFriends(c);
        else drawConfigs(c);

        drawFooter(c);
        if (themeOpen) drawThemePopup(c);
    }

    private void drawWindowBody(DrawContext c) {
        BeeeDraw.round(c, wx - 2, wy - 1, ww + 4, wh + 4, 11, 0x30000000);
        BeeeDraw.round(c, wx, wy, ww, wh, 9, BeeeTheme.window());
        if (navW > 0) {
            BeeeDraw.round(c, wx, wy, navW, wh, 9, BeeeTheme.sidebar());
            c.fill(wx + navW - 9, wy, wx + navW, wy + wh, BeeeTheme.sidebar());
            c.fill(wx + navW, wy + 8, wx + navW + 1, wy + wh - 8, cBorder());
        }
        BeeeDraw.ring(c, wx, wy, ww, wh, 9, cBorder());
        BeeeDraw.round(c, cx0 + cw0 / 2 - 14, wy + 2, 28, 2, 1, BeeeTheme.off());
    }

    private void select(Nav n) {
        clearFocus();
        view = n.view;
        if (n.cat != null) category = n.cat;
        scroll = 0;
        scrollTarget = 0;
        velocity = 0;
        search.setLength(0);
        status = "";
    }

    private boolean isSelected(Nav n) {
        return view == n.view && (n.cat == null || n.cat == category) && search.length() == 0;
    }

    private String playerName() {
        try {
            return client.getSession().getUsername();
        } catch (Throwable t) {
            return "Player";
        }
    }

    private void drawAvatar(DrawContext c, int x, int y, int size) {
        BeeeDraw.round(c, x, y, size, size, size / 3, cMid());
        String n = playerName();
        String ch = n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase(Locale.ROOT);
        BeeeDraw.textC(c, ch, x + size / 2, y + (size - 8) / 2, 0xFFFFFFFF);
    }

    private void drawNav(DrawContext c) {
        int layout = BeeeTheme.layout;
        if (layout == 0) {
            drawAvatar(c, wx + 10, wy + 10, 20);
            BeeeDraw.text(c, BeeeDraw.fit(playerName(), navW - 46), wx + 36, wy + 16, cText());
            int y = wy + 40;
            BeeeDraw.text(c, "Modules", wx + 10, y, cSub());
            y += 12;
            boolean clientHeader = false;
            for (Nav n : navs) {
                if (hidden(n)) continue;
                if (n.cat == null && !clientHeader) {
                    clientHeader = true;
                    y += 4;
                    BeeeDraw.text(c, "Client", wx + 10, y, cSub());
                    y += 12;
                }
                navRow(c, n, wx + 6, y, navW - 12, 17);
                y += 18;
            }
        } else if (layout == 1) {
            int y = wy + 36;
            for (Nav n : navs) {
                if (hidden(n)) continue;
                boolean sel = isSelected(n);
                int col = sel ? cA() : (hover(wx + 4, y, 22, 18) ? cText() : cSub());
                BeeeDraw.icon(c, n.icon, wx + 8, y + 4, col);
                if (sel) c.fill(wx + 1, y + 2, wx + 3, y + 16, cA());
                final Nav fn = n;
                zone(wx + 2, y, 26, 18, (mx, my, b) -> select(fn));
                y += 20;
            }
        } else {
            int x = wx + 8;
            int y = wy - 28;
            for (Nav n : navs) {
                if (hidden(n)) continue;
                boolean sel = isSelected(n);
                int tw = BeeeDraw.w(n.label) + 16;
                BeeeDraw.round(c, x, y, tw, 22, 6, sel ? cA() : cCard());
                BeeeDraw.textC(c, n.label, x + tw / 2, y + 7, sel ? 0xFFFFFFFF : cText());
                final Nav fn = n;
                zone(x, y, tw, 22, (mx, my, b) -> select(fn));
                x += tw + 4;
            }
        }
    }

    private void navRow(DrawContext c, Nav n, int x, int y, int w, int h) {
        boolean sel = isSelected(n);
        boolean hov = hover(x, y, w, h);
        if (sel) BeeeDraw.round(c, x, y, w, h, 5, BeeeDraw.alpha(cA(), 40));
        else if (hov) BeeeDraw.round(c, x, y, w, h, 5, BeeeDraw.alpha(cText(), 18));
        int ic = sel ? cA() : cSub();
        BeeeDraw.icon(c, n.icon, x + 4, y + (h - BeeeDraw.iconH(n.icon)) / 2, ic);
        BeeeDraw.text(c, n.label, x + 16, y + (h - 8) / 2, sel ? cText() : cSub());
        int cnt = navCount(n);
        if (cnt > 0) BeeeDraw.textR(c, String.valueOf(cnt), x + w - 4, y + (h - 8) / 2, cSub());
        final Nav fn = n;
        zone(x, y, w, h, (mx, my, b) -> select(fn));
    }

    private void drawHeader(DrawContext c) {
        int hx = cx0 + 8;
        int hy = wy + 12;
        int hw = cw0 - 16;

        int sw = Math.min(160, hw / 2);
        BeeeDraw.round(c, hx, hy, sw, 18, 5, cField());
        BeeeDraw.ring(c, hx, hy, sw, 18, 5, cBorder());
        BeeeDraw.icon(c, BeeeDraw.SEARCH, hx + 5, hy + 5, cSub());
        String q = search.length() == 0 ? "Search..." : search.toString();
        int qc = search.length() == 0 ? cSub() : cText();
        BeeeDraw.text(c, BeeeDraw.fit(q, sw - 24), hx + 16, hy + 5, qc);
        zone(hx, hy, sw, 18, (mx, my, b) -> {
            focusBuf = search;
            focusCommit = null;
        });

        int fx = hx + sw + 8;
        filterChip(c, "All", Filter.ALL, fx, hy, 28);
        filterChip(c, "On", Filter.ENABLED, fx + 32, hy, 28);
        filterChip(c, "Pin", Filter.PINNED, fx + 64, hy, 28);

        int tx = cx0 + cw0 - 28;
        BeeeDraw.round(c, tx, hy, 18, 18, 5, themeOpen ? cA() : cField());
        BeeeDraw.icon(c, BeeeTheme.dark ? BeeeDraw.MOON : BeeeDraw.SUN, tx + 5, hy + 5, cText());
        zone(tx, hy, 18, 18, (mx, my, b) -> themeOpen = !themeOpen);
    }

    private void filterChip(DrawContext c, String label, Filter f, int x, int y, int w) {
        boolean on = filter == f;
        BeeeDraw.round(c, x, y, w, 18, 5, on ? cA() : cField());
        BeeeDraw.textC(c, label, x + w / 2, y + 5, on ? 0xFFFFFFFF : cSub());
        zone(x, y, w, 18, (mx, my, b) -> {
            filter = f;
            scroll = scrollTarget = 0;
        });
    }

    private List<Module> baseList() {
        List<Module> out = new ArrayList<>();
        String q = search.toString().toLowerCase(Locale.ROOT);
        for (Module m : allModules()) {
            if (search.length() > 0) {
                if (!m.getName().toLowerCase(Locale.ROOT).contains(q)
                        && !m.getDescription().toLowerCase(Locale.ROOT).contains(q)) continue;
            } else if (view == View.CATEGORY && m.getCategory() != category) {
                continue;
            }
            if (filter == Filter.ENABLED && !m.isToggled()) continue;
            if (filter == Filter.PINNED && !isPinned(m)) continue;
            out.add(m);
        }
        return out;
    }

    private void drawModules(DrawContext c, List<Module> list, float dt) {
        clip = new int[]{vpX, vpY, vpX + vpW, vpY + vpH};
        int y = vpY - (int) scroll;
        c.enableScissor(vpX, vpY, vpX + vpW, vpY + vpH);
        contentHeight = 0;

        if (list.isEmpty()) {
            BeeeDraw.textC(c, "No modules yet", vpX + vpW / 2, vpY + vpH / 2 - 10, cSub());
            BeeeDraw.textC(c, "Try the HUD tab", vpX + vpW / 2, vpY + vpH / 2 + 4, cSub());
            c.disableScissor();
            clip = null;
            return;
        }

        for (Module m : list) {
            float target = expanded.contains(m) ? 1f : 0f;
            float a = anim.getOrDefault(m, 0f);
            a += (target - a) * Math.min(1f, dt * 12f);
            anim.put(m, a);

            int cardH = 28 + (int) (a * settingsHeight(m));
            if (y + cardH > vpY && y < vpY + vpH) {
                drawModuleCard(c, m, vpX, y, vpW - 9, cardH, a);
            }
            y += cardH + 4;
            contentHeight += cardH + 4;
        }
        c.disableScissor();
        clip = null;
        scrollTarget = Math.min(scrollTarget, Math.max(0, contentHeight - vpH));

        if (contentHeight > vpH) {
            int barH = Math.max(20, vpH * vpH / contentHeight);
            int barY = vpY + (int) ((vpH - barH) * (scroll / Math.max(1, contentHeight - vpH)));
            BeeeDraw.round(c, vpX + vpW - 5, barY, 5, barH, 2, cA());
        }
    }

    private int settingsHeight(Module m) {
        int h = 26; // keybind row
        for (Setting<?> s : m.getRegistry()) h += 22;
        return h;
    }

    private void drawModuleCard(DrawContext c, Module m, int x, int y, int w, int h, float expand) {
        boolean on = m.isToggled();
        boolean hov = hover(x, y, w, 28);
        BeeeDraw.round(c, x, y, w, h, 7, hov ? BeeeTheme.cardHi() : cCard());
        BeeeDraw.ring(c, x, y, w, h, 7, cBorder());

        int tx = x + 8;
        int ty = y + 8;
        BeeeDraw.round(c, tx, ty, 22, 12, 6, on ? cA() : BeeeTheme.off());
        BeeeDraw.circle(c, on ? tx + 16 : tx + 6, ty + 6, 4, 0xFFFFFFFF);
        zone(x, y, 34, 28, (mx, my, b) -> toggleModule(m));

        BeeeDraw.text(c, m.getName(), x + 36, y + 10, on ? cText() : cSub());

        boolean pinned = isPinned(m);
        int px = x + w - 36;
        BeeeDraw.icon(c, BeeeDraw.STAR, px, y + 10, pinned ? cA() : cSub());
        zone(px - 4, y, 18, 28, (mx, my, b) -> togglePin(m));

        int ex = x + w - 18;
        BeeeDraw.icon(c, expand > 0.5f ? BeeeDraw.CHEV_D : BeeeDraw.CHEV_R, ex, y + 11, cSub());
        zone(ex - 4, y, 22, 28, (mx, my, b) -> toggleExpanded(m));

        if (!m.getKeybind().isEmpty()) {
            String kd = m.getKeybind().getDisplay();
            BeeeDraw.textR(c, kd, x + w - 42, y + 10, cSub());
        }

        if (expand > 0.05f) {
            int sy = y + 30;
            c.enableScissor(x, y, x + w, y + h);
            for (Setting<?> s : m.getRegistry()) {
                drawSetting(c, s, x + 10, sy, w - 20);
                sy += 22;
            }
            drawKeyRow(c, m, x + 10, sy, w - 20);
            c.disableScissor();
        }

        zone(x + 36, y, w - 76, 28, (mx, my, b) -> toggleExpanded(m));
    }

    private void drawSetting(DrawContext c, Setting<?> s, int x, int y, int w) {
        if (s instanceof ActionSetting action) {
            button(c, s.getName(), x, y + 1, w, () -> action.get().run());
            return;
        }
        if (s instanceof ListSetting list) {
            button(c, s.getName() + " (" + list.get().size() + " selected)", x, y + 1, w,
                    () -> client.setScreen(new ListPickerScreen(this, list)));
            return;
        }
        BeeeDraw.text(c, s.getName(), x, y + 4, cSub());
        Object v = s.get();
        if (s instanceof SliderSetting slider) {
            int bw = Math.max(40, w / 2);
            int bx = x + w - bw - 34;
            float t = (slider.get() - slider.min()) / (slider.max() - slider.min());
            if (s instanceof ColorSetting) {
                for (int i = 0; i < bw; i++) {
                    float hue = slider.min() + i / (float) bw * (slider.max() - slider.min());
                    c.fill(bx + i, y + 5, bx + i + 1, y + 13, ColorSetting.argb(hue));
                }
            } else {
                BeeeDraw.round(c, bx, y + 7, bw, 4, 2, BeeeTheme.off());
            }
            BeeeDraw.circle(c, bx + (int) (t * bw), y + 9, 6,
                    s instanceof ColorSetting color ? color.argb() : cA());
            float val = slider.get();
            String text = val == Math.round(val) ? String.valueOf(Math.round(val)) : String.format(Locale.ROOT, "%.1f", val);
            if (!(s instanceof ColorSetting)) BeeeDraw.textR(c, text, x + w, y + 5, cText());
            Drag set = (mx, my) -> slider.set(slider.min()
                    + Math.max(0f, Math.min(1f, (mx - bx) / (float) bw)) * (slider.max() - slider.min()));
            zoneDrag(bx - 8, y - 2, bw + 16, 22, (mx, my, btn) -> set.run(mx, my), set);
        } else if (s instanceof ChoiceSetting choice) {
            button(c, choice.get(), x + w / 3, y + 1, w - w / 3, null);
            zone(x + w / 3, y + 1, w - w / 3, 18, (mx, my, btn) -> choice.cycle(btn == 1 ? -1 : 1));
        } else if (v instanceof Boolean b) {
            int bx = x + w - 28;
            BeeeDraw.round(c, bx, y + 3, 22, 12, 6, b ? cA() : BeeeTheme.off());
            BeeeDraw.circle(c, b ? bx + 16 : bx + 6, y + 9, 4, 0xFFFFFFFF);
            @SuppressWarnings("unchecked")
            Setting<Boolean> sb = (Setting<Boolean>) s;
            zone(x, y - 2, w, 22, (mx, my, btn) -> sb.set(!sb.get()));
        }
    }

    private void drawKeyRow(DrawContext c, Module m, int x, int y, int w) {
        BeeeDraw.text(c, "Keybind", x, y + 4, cSub());
        String text = bindingModule == m ? "Press a key (Esc clears)" : m.getKeybind().getDisplay();
        button(c, text, x + w / 3, y + 1, w - w / 3, () -> bindingModule = m);
    }

    private void button(DrawContext c, String label, int x, int y, int w, Runnable action) {
        BeeeDraw.round(c, x, y, w, 18, 4, hover(x, y, w, 18) ? BeeeTheme.cardHi() : cField());
        BeeeDraw.textC(c, BeeeDraw.fit(label, w - 6), x + w / 2, y + 5, cText());
        if (action != null) zone(x, y, w, 18, (mx, my, btn) -> action.run());
    }

    // ---- Friends and Configs pages share the module list's scrolling ----

    private final StringBuilder friendName = new StringBuilder();
    private final StringBuilder configName = new StringBuilder();
    private String confirmDelete;
    private int rowY;

    private void beginList(DrawContext c) {
        clip = new int[]{vpX, vpY, vpX + vpW, vpY + vpH};
        c.enableScissor(vpX, vpY, vpX + vpW, vpY + vpH);
        rowY = vpY - (int) scroll;
    }

    private void endList(DrawContext c) {
        c.disableScissor();
        clip = null;
        contentHeight = rowY + (int) scroll - vpY;
        scrollTarget = clampScroll(scrollTarget);
        if (contentHeight > vpH) {
            int barH = Math.max(20, vpH * vpH / contentHeight);
            int barY = vpY + (int) ((vpH - barH) * (scroll / Math.max(1, contentHeight - vpH)));
            BeeeDraw.round(c, vpX + vpW - 5, barY, 5, barH, 2, cA());
        }
    }

    private void heading(DrawContext c, String text) {
        BeeeDraw.text(c, text, vpX + 4, rowY + 6, cSub());
        rowY += 20;
    }

    /** A text box with one button beside it. */
    private void inputRow(DrawContext c, StringBuilder buf, String hint, String action, Runnable run) {
        int w = vpW - 9, bw = 62;
        BeeeDraw.round(c, vpX, rowY, w - bw - 4, 18, 4, cField());
        if (focusBuf == buf) BeeeDraw.ring(c, vpX, rowY, w - bw - 4, 18, 4, cA());
        BeeeDraw.text(c, BeeeDraw.fit(buf.length() == 0 ? hint : buf.toString(), w - bw - 14), vpX + 5, rowY + 5,
                buf.length() == 0 ? cSub() : cText());
        zone(vpX, rowY, w - bw - 4, 18, (mx, my, b) -> {
            focusBuf = buf;
            focusCommit = null;
        });
        button(c, action, vpX + w - bw, rowY, bw, run);
        rowY += 22;
    }

    /** A named row with buttons on the right: label/action pairs. */
    private void entryRow(DrawContext c, String name, String[] labels, Runnable[] actions) {
        int w = vpW - 9, bw = 46;
        BeeeDraw.round(c, vpX, rowY, w, 22, 6, cCard());
        BeeeDraw.text(c, BeeeDraw.fit(name, w - labels.length * (bw + 2) - 14), vpX + 8, rowY + 7, cText());
        int x = vpX + w - labels.length * (bw + 2);
        for (int i = 0; i < labels.length; i++) {
            button(c, labels[i], x, rowY + 2, bw, actions[i]);
            x += bw + 2;
        }
        rowY += 24;
    }

    private void drawFriends(DrawContext c) {
        beginList(c);
        inputRow(c, friendName, "Player name...", "Add", () -> {
            status = Friends.add(friendName.toString()) ? "Friend added" : "Invalid name";
            friendName.setLength(0);
        });
        heading(c, "Friends (combat modules ignore them)");
        for (String name : Friends.list()) {
            entryRow(c, name, new String[]{"Remove"}, new Runnable[]{() -> Friends.remove(name)});
        }
        heading(c, "Online");
        if (client.getNetworkHandler() != null) {
            String self = playerName();
            List<String> online = client.getNetworkHandler().getPlayerList().stream()
                    .map(e -> e.getProfile().name())
                    .filter(n -> !n.equals(self) && !Friends.is(n)).sorted().limit(100).toList();
            for (String name : online) {
                entryRow(c, name, new String[]{"Add"}, new Runnable[]{() -> Friends.add(name)});
            }
        }
        endList(c);
    }

    private void drawConfigs(DrawContext c) {
        beginList(c);
        inputRow(c, configName, "New config name...", "Save", () -> {
            List<String> names = ConfigManager.profileNames();
            String name = configName.toString().trim();
            for (int i = 1; name.isEmpty(); i++) {
                if (!names.contains("config-" + i)) name = "config-" + i;
            }
            status = ConfigManager.saveProfile(name) ? "Saved " + name : "Save failed";
            configName.setLength(0);
        });
        heading(c, "Saved configs (folder: beee/configs)");
        for (String name : ConfigManager.profileNames()) {
            boolean sure = name.equals(confirmDelete);
            entryRow(c, name, new String[]{"Load", "Save", sure ? "Sure?" : "Delete"}, new Runnable[]{
                    () -> status = ConfigManager.loadProfile(name) ? "Loaded " + name : "Load failed",
                    () -> status = ConfigManager.saveProfile(name) ? "Overwrote " + name : "Save failed",
                    () -> {
                        if (sure) ConfigManager.deleteProfile(name);
                        confirmDelete = sure ? null : name;
                    }});
        }
        endList(c);
    }

    private void drawFooter(DrawContext c) {
        int fy = wy + wh - 12;
        String left = cntAll + " modules  ·  " + cntOn + " on  ·  " + cntPin + " pinned";
        BeeeDraw.text(c, left, cx0 + 8, fy, cSub());
        if (!status.isEmpty()) BeeeDraw.textR(c, status, cx0 + cw0 - 8, fy, cA());
    }

    private void drawThemePopup(DrawContext c) {
        int pw = 200;
        int ph = 160;
        int px = cx0 + cw0 - pw - 8;
        int py = wy + 36;
        BeeeDraw.round(c, px, py, pw, ph, 8, BeeeTheme.window());
        BeeeDraw.ring(c, px, py, pw, ph, 8, cBorder());
        BeeeDraw.text(c, "Theme", px + 10, py + 10, cText());

        BeeeDraw.text(c, "Dark mode", px + 10, py + 30, cSub());
        int bx = px + pw - 36;
        BeeeDraw.round(c, bx, py + 28, 22, 12, 6, BeeeTheme.dark ? cA() : BeeeTheme.off());
        BeeeDraw.circle(c, BeeeTheme.dark ? bx + 16 : bx + 6, py + 34, 4, 0xFFFFFFFF);
        zone(bx, py + 28, 22, 12, (mx, my, b) -> {
            BeeeTheme.dark = !BeeeTheme.dark;
            BeeeTheme.save();
        });

        BeeeDraw.text(c, "Accent", px + 10, py + 50, cSub());
        int ax = px + 10;
        int ay = py + 66;
        for (int i = 0; i < BeeeTheme.ACCENT_A.length; i++) {
            boolean sel = BeeeTheme.accent == i;
            BeeeDraw.round(c, ax, ay, 18, 18, 5, BeeeTheme.ACCENT_A[i]);
            if (sel) BeeeDraw.ring(c, ax - 1, ay - 1, 20, 20, 6, 0xFFFFFFFF);
            final int idx = i;
            zone(ax, ay, 18, 18, (mx, my, b) -> {
                BeeeTheme.accent = idx;
                BeeeTheme.save();
            });
            ax += 22;
            if (ax > px + pw - 28) {
                ax = px + 10;
                ay += 22;
            }
        }

        BeeeDraw.text(c, "Layout", px + 10, py + 120, cSub());
        String[] layouts = {"Sidebar", "Icons", "Top"};
        int lx = px + 10;
        for (int i = 0; i < 3; i++) {
            boolean sel = BeeeTheme.layout == i;
            int lw = BeeeDraw.w(layouts[i]) + 12;
            BeeeDraw.round(c, lx, py + 134, lw, 16, 4, sel ? cA() : cField());
            BeeeDraw.textC(c, layouts[i], lx + lw / 2, py + 138, sel ? 0xFFFFFFFF : cSub());
            final int li = i;
            zone(lx, py + 134, lw, 16, (mx, my, b) -> {
                BeeeTheme.layout = li;
                BeeeTheme.save();
            });
            lx += lw + 4;
        }
    }

    private void clearFocus() {
        if (focusCommit != null && focusBuf != null) focusCommit.run();
        focusBuf = null;
        focusCommit = null;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();

        pressX = (int) mx;
        pressY = (int) my;
        pressBtn = button;
        pressInViewport = mx >= vpX && mx < vpX + vpW && my >= vpY && my < vpY + vpH;
        pressed = null;
        dragZone = null;
        touch = Touch.NONE;
        velocity = 0;
        if (pressInViewport && !themeOpen && button == 0) {
            for (int i = zones.size() - 1; i >= 0 && pressed == null; i--) {
                if (zones.get(i).has((int) mx, (int) my)) pressed = zones.get(i);
            }
            boolean onBar = contentHeight > vpH && mx >= vpX + vpW - 10;
            touch = onBar ? Touch.BAR : Touch.PENDING;
            touchScroll = scroll;
            lastDragY = my;
            lastDragNanos = System.nanoTime();
            return true;
        }
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone z = zones.get(i);
            if (z.has((int) mx, (int) my)) {
                pressed = z;
                if (z.drag != null) dragZone = z;
                if (z.click != null) z.click.run((int) mx, (int) my, button);
                return true;
            }
        }
        if (themeOpen) {
            themeOpen = false;
            return true;
        }
        if (mx < wx || mx > wx + ww || my < wy || my > wy + wh) {
            close();
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (windowDirty) {
            BeeeTheme.save();
            windowDirty = false;
        }
        if (touch == Touch.PENDING && pressed != null && pressed.click != null) {
            pressed.click.run(pressX, pressY, pressBtn);
        }
        // No fling if the finger rested before lifting.
        if (touch != Touch.SCROLL || System.nanoTime() - lastDragNanos > 100_000_000L) velocity = 0;
        touch = Touch.NONE;
        dragZone = null;
        pressed = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        int mx = (int) click.x(), my = (int) click.y();
        if (touch == Touch.PENDING) {
            int ax = Math.abs(mx - pressX), ay = Math.abs(my - pressY);
            if (Math.max(ax, ay) <= 4) return true;
            touch = pressed != null && pressed.drag != null && ax >= ay ? Touch.SLIDER : Touch.SCROLL;
        }
        if (touch == Touch.SLIDER) {
            pressed.drag.run(mx, my);
            return true;
        }
        if (touch == Touch.SCROLL) {
            scroll = scrollTarget = clampScroll(touchScroll + pressY - (float) click.y());
            long now = System.nanoTime();
            float secs = Math.max(0.008f, (now - lastDragNanos) / 1_000_000_000f);
            velocity = (float) (lastDragY - click.y()) / secs;
            lastDragY = click.y();
            lastDragNanos = now;
            return true;
        }
        if (touch == Touch.BAR) {
            float t = (float) (click.y() - vpY) / vpH;
            scroll = scrollTarget = clampScroll(t * contentHeight - vpH / 2f);
            return true;
        }
        if (dragZone != null && dragZone.drag != null) {
            dragZone.drag.run(mx, my);
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (mx >= vpX && mx < vpX + vpW && my >= vpY && my < vpY + vpH) {
            scrollTarget = Math.max(0, Math.min(Math.max(0, contentHeight - vpH), scrollTarget - (float) v * 40));
            return true;
        }
        return super.mouseScrolled(mx, my, h, v);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();

        if (bindingModule != null) {
            bindingModule.getKeybind().set(key == GLFW.GLFW_KEY_ESCAPE ? -1 : key, false);
            bindingModule = null;
            ConfigManager.save();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (themeOpen) {
                themeOpen = false;
                return true;
            }
            if (focusBuf != null) {
                clearFocus();
                return true;
            }
            close();
            return true;
        }
        if (focusBuf != null) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && focusBuf.length() > 0) {
                focusBuf.setLength(focusBuf.length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER) {
                clearFocus();
                return true;
            }
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (focusBuf != null && input.isValidChar()) {
            focusBuf.append(input.asString());
            return true;
        }
        return super.charTyped(input);
    }

    @Override
    public void removed() {
        remember();
        ConfigManager.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
