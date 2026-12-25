package me.kynex.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import me.kynex.api.Category;
import me.kynex.api.Keybind;
import me.kynex.api.Setting;
import me.kynex.module.Module;
import me.kynex.module.ModuleManager;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Kynex Hub GUI — floating window, category sidebar / icon rail / top dock,
 * module cards with inline settings, search, pinned modules, theme popup.
 * Module list comes from ModuleManager (empty until you register modules).
 */
public final class KynexScreen extends Screen {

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
            Category.EXPLOIT, Category.MISC, Category.CLIENT, Category.HUD
    };

    private View view = View.CATEGORY;
    private Category category = Category.COMBAT;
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
    private boolean windowDirty;
    private long lastNanos = System.nanoTime();
    private int curMx, curMy;

    public KynexScreen() {
        super(Text.literal("Kynex"));
        KynexTheme.load();
        for (Category c : CATS) {
            navs.add(new Nav(c.getName(), iconFor(c), View.CATEGORY, c));
        }
        navs.add(new Nav("Friends", KynexDraw.PEOPLE, View.FRIENDS, null));
        navs.add(new Nav("Configs", KynexDraw.FOLDER, View.CONFIGS, null));
    }

    private static String[] iconFor(Category c) {
        return switch (c) {
            case COMBAT -> KynexDraw.CROSSHAIR;
            case MOVEMENT -> KynexDraw.MOVEMENT;
            case RENDER -> KynexDraw.EYE;
            case PLAYER -> KynexDraw.PERSON;
            case EXPLOIT -> KynexDraw.BOLT;
            case MISC -> KynexDraw.GRID;
            case CLIENT -> KynexDraw.GEAR;
            default -> KynexDraw.MONITOR;
        };
    }

    private static int cText() { return KynexTheme.text(); }
    private static int cSub() { return KynexTheme.sub(); }
    private static int cCard() { return KynexTheme.card(); }
    private static int cField() { return KynexTheme.field(); }
    private static int cBorder() { return KynexTheme.border(); }
    private static int cA() { return KynexTheme.a(); }
    private static int cB() { return KynexTheme.b(); }
    private static int cMid() { return KynexDraw.mix(KynexTheme.a(), KynexTheme.b(), 0.5f); }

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
        return KynexTheme.pinned.contains(m.getName());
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

    private void toggleModule(Module m) {
        m.toggle();
    }

    private void togglePin(Module m) {
        if (!KynexTheme.pinned.remove(m.getName())) KynexTheme.pinned.add(m.getName());
        KynexTheme.save();
    }

    private void layoutWindow() {
        int maxW = Math.max(240, width - 8);
        int maxH = Math.max(180, height - 8);
        ww = Math.max(240, Math.min(KynexTheme.winW, maxW));
        wh = Math.max(180, Math.min(KynexTheme.winH, maxH));
        int dock = KynexTheme.layout == 2 ? 32 : 0;
        if (KynexTheme.winX < 0 || KynexTheme.winY < 0) {
            KynexTheme.winX = (width - ww) / 2;
            KynexTheme.winY = Math.max(dock + 4, (height - wh) / 2);
        }
        wx = Math.max(0, Math.min(KynexTheme.winX, Math.max(0, width - ww)));
        wy = Math.max(dock + 2, Math.min(KynexTheme.winY, Math.max(dock + 2, height - wh)));
        navW = KynexTheme.layout == 0 ? 112 : KynexTheme.layout == 1 ? 30 : 0;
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

        scroll += (scrollTarget - scroll) * Math.min(1f, dt * 16f);
        if (Math.abs(scrollTarget - scroll) < 0.3f) scroll = scrollTarget;

        zoneDrag(wx, wy, ww, 36, (x, y, b) -> {
            dragOffX = x - wx;
            dragOffY = y - wy;
        }, (x, y) -> {
            KynexTheme.winX = x - dragOffX;
            KynexTheme.winY = y - dragOffY;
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
        else if (view == View.FRIENDS) drawStubPage(c, "Friends", "No friends system yet — add later.");
        else drawStubPage(c, "Configs", "No config system yet — add later.");

        drawFooter(c);
        if (themeOpen) drawThemePopup(c);
    }

    private void drawWindowBody(DrawContext c) {
        KynexDraw.round(c, wx - 2, wy - 1, ww + 4, wh + 4, 11, 0x30000000);
        KynexDraw.round(c, wx, wy, ww, wh, 9, KynexTheme.window());
        if (navW > 0) {
            KynexDraw.round(c, wx, wy, navW, wh, 9, KynexTheme.sidebar());
            c.fill(wx + navW - 9, wy, wx + navW, wy + wh, KynexTheme.sidebar());
            c.fill(wx + navW, wy + 8, wx + navW + 1, wy + wh - 8, cBorder());
        }
        KynexDraw.ring(c, wx, wy, ww, wh, 9, cBorder());
        KynexDraw.round(c, cx0 + cw0 / 2 - 14, wy + 2, 28, 2, 1, KynexTheme.off());
    }

    private void select(Nav n) {
        clearFocus();
        view = n.view;
        if (n.cat != null) category = n.cat;
        scroll = 0;
        scrollTarget = 0;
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
        KynexDraw.round(c, x, y, size, size, size / 3, cMid());
        String n = playerName();
        String ch = n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase(Locale.ROOT);
        KynexDraw.textC(c, ch, x + size / 2, y + (size - 8) / 2, 0xFFFFFFFF);
    }

    private void drawNav(DrawContext c) {
        int layout = KynexTheme.layout;
        if (layout == 0) {
            drawAvatar(c, wx + 10, wy + 10, 20);
            KynexDraw.text(c, KynexDraw.fit(playerName(), navW - 46), wx + 36, wy + 16, cText());
            int y = wy + 40;
            KynexDraw.text(c, "Modules", wx + 10, y, cSub());
            y += 12;
            boolean clientHeader = false;
            for (Nav n : navs) {
                if (n.cat == null && !clientHeader) {
                    clientHeader = true;
                    y += 4;
                    KynexDraw.text(c, "Client", wx + 10, y, cSub());
                    y += 12;
                }
                navRow(c, n, wx + 6, y, navW - 12, 17);
                y += 18;
            }
        } else if (layout == 1) {
            int y = wy + 36;
            for (Nav n : navs) {
                boolean sel = isSelected(n);
                int col = sel ? cA() : (hover(wx + 4, y, 22, 18) ? cText() : cSub());
                KynexDraw.icon(c, n.icon, wx + 8, y + 4, col);
                if (sel) c.fill(wx + 1, y + 2, wx + 3, y + 16, cA());
                final Nav fn = n;
                zone(wx + 2, y, 26, 18, (mx, my, b) -> select(fn));
                y += 20;
            }
        } else {
            int x = wx + 8;
            int y = wy - 28;
            for (Nav n : navs) {
                boolean sel = isSelected(n);
                int tw = KynexDraw.w(n.label) + 16;
                KynexDraw.round(c, x, y, tw, 22, 6, sel ? cA() : cCard());
                KynexDraw.textC(c, n.label, x + tw / 2, y + 7, sel ? 0xFFFFFFFF : cText());
                final Nav fn = n;
                zone(x, y, tw, 22, (mx, my, b) -> select(fn));
                x += tw + 4;
            }
        }
    }

    private void navRow(DrawContext c, Nav n, int x, int y, int w, int h) {
        boolean sel = isSelected(n);
        boolean hov = hover(x, y, w, h);
        if (sel) KynexDraw.round(c, x, y, w, h, 5, KynexDraw.alpha(cA(), 40));
        else if (hov) KynexDraw.round(c, x, y, w, h, 5, KynexDraw.alpha(cText(), 18));
        int ic = sel ? cA() : cSub();
        KynexDraw.icon(c, n.icon, x + 4, y + (h - KynexDraw.iconH(n.icon)) / 2, ic);
        KynexDraw.text(c, n.label, x + 16, y + (h - 8) / 2, sel ? cText() : cSub());
        int cnt = navCount(n);
        if (cnt > 0) KynexDraw.textR(c, String.valueOf(cnt), x + w - 4, y + (h - 8) / 2, cSub());
        final Nav fn = n;
        zone(x, y, w, h, (mx, my, b) -> select(fn));
    }

    private void drawHeader(DrawContext c) {
        int hx = cx0 + 8;
        int hy = wy + 12;
        int hw = cw0 - 16;

        int sw = Math.min(160, hw / 2);
        KynexDraw.round(c, hx, hy, sw, 18, 5, cField());
        KynexDraw.ring(c, hx, hy, sw, 18, 5, cBorder());
        KynexDraw.icon(c, KynexDraw.SEARCH, hx + 5, hy + 5, cSub());
        String q = search.length() == 0 ? "Search..." : search.toString();
        int qc = search.length() == 0 ? cSub() : cText();
        KynexDraw.text(c, KynexDraw.fit(q, sw - 24), hx + 16, hy + 5, qc);
        zone(hx, hy, sw, 18, (mx, my, b) -> {
            focusBuf = search;
            focusCommit = null;
        });

        int fx = hx + sw + 8;
        filterChip(c, "All", Filter.ALL, fx, hy, 28);
        filterChip(c, "On", Filter.ENABLED, fx + 32, hy, 28);
        filterChip(c, "Pin", Filter.PINNED, fx + 64, hy, 28);

        int tx = cx0 + cw0 - 28;
        KynexDraw.round(c, tx, hy, 18, 18, 5, themeOpen ? cA() : cField());
        KynexDraw.icon(c, KynexTheme.dark ? KynexDraw.MOON : KynexDraw.SUN, tx + 5, hy + 5, cText());
        zone(tx, hy, 18, 18, (mx, my, b) -> themeOpen = !themeOpen);
    }

    private void filterChip(DrawContext c, String label, Filter f, int x, int y, int w) {
        boolean on = filter == f;
        KynexDraw.round(c, x, y, w, 18, 5, on ? cA() : cField());
        KynexDraw.textC(c, label, x + w / 2, y + 5, on ? 0xFFFFFFFF : cSub());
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
        contentHeight = 0;

        if (list.isEmpty()) {
            KynexDraw.textC(c, "No modules yet", vpX + vpW / 2, vpY + vpH / 2 - 10, cSub());
            KynexDraw.textC(c, "Register modules in ModuleManager", vpX + vpW / 2, vpY + vpH / 2 + 4, cSub());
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
                drawModuleCard(c, m, vpX, y, vpW - 6, cardH, a);
            }
            y += cardH + 4;
            contentHeight += cardH + 4;
        }
        clip = null;

        if (contentHeight > vpH) {
            int barH = Math.max(20, vpH * vpH / contentHeight);
            int barY = vpY + (int) ((vpH - barH) * (scroll / Math.max(1, contentHeight - vpH)));
            KynexDraw.round(c, vpX + vpW - 3, barY, 3, barH, 1, cBorder());
        }
    }

    private int settingsHeight(Module m) {
        int h = 4;
        for (Setting<?> s : m.getRegistry()) h += 18;
        return h;
    }

    private void drawModuleCard(DrawContext c, Module m, int x, int y, int w, int h, float expand) {
        boolean on = m.isToggled();
        boolean hov = hover(x, y, w, 28);
        KynexDraw.round(c, x, y, w, h, 7, hov ? KynexTheme.cardHi() : cCard());
        KynexDraw.ring(c, x, y, w, h, 7, cBorder());

        int tx = x + 8;
        int ty = y + 8;
        KynexDraw.round(c, tx, ty, 22, 12, 6, on ? cA() : KynexTheme.off());
        KynexDraw.circle(c, on ? tx + 16 : tx + 6, ty + 6, 4, 0xFFFFFFFF);
        zone(tx, ty, 22, 12, (mx, my, b) -> toggleModule(m));

        KynexDraw.text(c, m.getName(), x + 36, y + 10, on ? cText() : cSub());

        boolean pinned = isPinned(m);
        int px = x + w - 36;
        KynexDraw.icon(c, KynexDraw.STAR, px, y + 10, pinned ? cA() : cSub());
        zone(px - 2, y + 6, 14, 14, (mx, my, b) -> togglePin(m));

        int ex = x + w - 18;
        KynexDraw.icon(c, expand > 0.5f ? KynexDraw.CHEV_D : KynexDraw.CHEV_R, ex, y + 11, cSub());
        zone(ex - 4, y + 6, 16, 16, (mx, my, b) -> {
            if (expanded.contains(m)) expanded.remove(m);
            else expanded.add(m);
        });

        if (!m.getKeybind().isEmpty()) {
            String kd = m.getKeybind().getDisplay();
            KynexDraw.textR(c, kd, x + w - 42, y + 10, cSub());
        }

        if (expand > 0.05f) {
            int sy = y + 30;
            for (Setting<?> s : m.getRegistry()) {
                drawSetting(c, s, x + 10, sy, w - 20);
                sy += 18;
            }
        }

        zone(x + 36, y, w - 70, 28, (mx, my, b) -> {
            if (b == 1) {
                if (expanded.contains(m)) expanded.remove(m);
                else expanded.add(m);
            }
        });
    }

    private void drawSetting(DrawContext c, Setting<?> s, int x, int y, int w) {
        KynexDraw.text(c, s.getName(), x, y + 4, cSub());
        Object v = s.get();
        if (v instanceof Boolean b) {
            int bx = x + w - 28;
            KynexDraw.round(c, bx, y + 3, 22, 12, 6, b ? cA() : KynexTheme.off());
            KynexDraw.circle(c, b ? bx + 16 : bx + 6, y + 9, 4, 0xFFFFFFFF);
            @SuppressWarnings("unchecked")
            Setting<Boolean> sb = (Setting<Boolean>) s;
            zone(bx, y + 3, 22, 12, (mx, my, btn) -> sb.set(!sb.get()));
        } else {
            String text = String.valueOf(v);
            KynexDraw.textR(c, KynexDraw.fit(text, 80), x + w, y + 4, cText());
        }
    }

    private void drawStubPage(DrawContext c, String title, String msg) {
        KynexDraw.textC(c, title, vpX + vpW / 2, vpY + 20, cText());
        KynexDraw.textC(c, msg, vpX + vpW / 2, vpY + 40, cSub());
    }

    private void drawFooter(DrawContext c) {
        int fy = wy + wh - 12;
        String left = cntAll + " modules  ·  " + cntOn + " on  ·  " + cntPin + " pinned";
        KynexDraw.text(c, left, cx0 + 8, fy, cSub());
        if (!status.isEmpty()) KynexDraw.textR(c, status, cx0 + cw0 - 8, fy, cA());
    }

    private void drawThemePopup(DrawContext c) {
        int pw = 200;
        int ph = 160;
        int px = cx0 + cw0 - pw - 8;
        int py = wy + 36;
        KynexDraw.round(c, px, py, pw, ph, 8, KynexTheme.window());
        KynexDraw.ring(c, px, py, pw, ph, 8, cBorder());
        KynexDraw.text(c, "Theme", px + 10, py + 10, cText());

        KynexDraw.text(c, "Dark mode", px + 10, py + 30, cSub());
        int bx = px + pw - 36;
        KynexDraw.round(c, bx, py + 28, 22, 12, 6, KynexTheme.dark ? cA() : KynexTheme.off());
        KynexDraw.circle(c, KynexTheme.dark ? bx + 16 : bx + 6, py + 34, 4, 0xFFFFFFFF);
        zone(bx, py + 28, 22, 12, (mx, my, b) -> {
            KynexTheme.dark = !KynexTheme.dark;
            KynexTheme.save();
        });

        KynexDraw.text(c, "Accent", px + 10, py + 50, cSub());
        int ax = px + 10;
        int ay = py + 66;
        for (int i = 0; i < KynexTheme.ACCENT_A.length; i++) {
            boolean sel = KynexTheme.accent == i;
            KynexDraw.round(c, ax, ay, 18, 18, 5, KynexTheme.ACCENT_A[i]);
            if (sel) KynexDraw.ring(c, ax - 1, ay - 1, 20, 20, 6, 0xFFFFFFFF);
            final int idx = i;
            zone(ax, ay, 18, 18, (mx, my, b) -> {
                KynexTheme.accent = idx;
                KynexTheme.save();
            });
            ax += 22;
            if (ax > px + pw - 28) {
                ax = px + 10;
                ay += 22;
            }
        }

        KynexDraw.text(c, "Layout", px + 10, py + 120, cSub());
        String[] layouts = {"Sidebar", "Icons", "Top"};
        int lx = px + 10;
        for (int i = 0; i < 3; i++) {
            boolean sel = KynexTheme.layout == i;
            int lw = KynexDraw.w(layouts[i]) + 12;
            KynexDraw.round(c, lx, py + 134, lw, 16, 4, sel ? cA() : cField());
            KynexDraw.textC(c, layouts[i], lx + lw / 2, py + 138, sel ? 0xFFFFFFFF : cSub());
            final int li = i;
            zone(lx, py + 134, lw, 16, (mx, my, b) -> {
                KynexTheme.layout = li;
                KynexTheme.save();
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
            KynexTheme.save();
            windowDirty = false;
        }
        dragZone = null;
        pressed = null;
        scrollDragging = false;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragZone != null && dragZone.drag != null) {
            dragZone.drag.run((int) click.x(), (int) click.y());
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (mx >= vpX && mx < vpX + vpW && my >= vpY && my < vpY + vpH) {
            scrollTarget = Math.max(0, Math.min(Math.max(0, contentHeight - vpH), scrollTarget - (float) v * 24));
            return true;
        }
        return super.mouseScrolled(mx, my, h, v);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();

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
        if (bindingModule != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                bindingModule.getKeybind().set(-1, false);
            } else {
                bindingModule.getKeybind().set(key, false);
            }
            bindingModule = null;
            return true;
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
    public boolean shouldPause() {
        return false;
    }
}
