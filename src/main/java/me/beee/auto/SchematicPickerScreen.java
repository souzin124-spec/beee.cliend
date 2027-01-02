package me.beee.auto;

import java.nio.file.Files;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import me.beee.gui.BeeeDraw;
import me.beee.gui.BeeeTheme;
import me.beee.module.ConfigManager;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Schematic list. Files that can be built in this game version get a blue frame and can be picked. */
public final class SchematicPickerScreen extends Screen {
    private static final int ROW = 30, TOP = 40, BLUE = 0xFF3D8BFF;
    private static final long MAX_BYTES = 8L * 1024 * 1024;

    /** Result of reading one file. */
    private record Info(boolean ok, String text) {
    }

    private final Screen parent;
    private final Map<String, Info> checked = new HashMap<>();
    private List<String> files = List.of();
    private float scroll, startScroll;
    private double startY;
    private boolean moved, inList;

    public SchematicPickerScreen(Screen parent) {
        super(Text.literal("Schematics"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        files = SchematicModule.files();
    }

    private static Info inspect(String name) {
        try {
            var path = SchematicModule.folder().resolve(name);
            if (Files.size(path) > MAX_BYTES) return new Info(false, "File too large");
            Set<String> unknown = new LinkedHashSet<>();
            var blocks = SchematicFile.read(path, unknown, new java.util.HashMap<>());
            if (!unknown.isEmpty()) return new Info(false, "Unknown block: " + unknown.iterator().next());
            if (blocks.isEmpty()) return new Info(false, "No blocks found");
            int x = 0, y = 0, z = 0;
            for (var p : blocks.keySet()) {
                x = Math.max(x, p.getX() + 1);
                y = Math.max(y, p.getY() + 1);
                z = Math.max(z, p.getZ() + 1);
            }
            return new Info(true, x + " x " + y + " x " + z + ", " + blocks.size() + " blocks");
        } catch (Exception e) {
            return new Info(false, "Cannot be read");
        }
    }

    private int rowWidth() {
        return Math.min(280, width - 16);
    }

    private float maxScroll() {
        return Math.max(0, files.size() * ROW - (height - TOP - 4));
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0xC0000000);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        // Read one file per frame so a large folder does not freeze the screen.
        files.stream().filter(f -> !checked.containsKey(f)).findFirst()
                .ifPresent(f -> checked.put(f, inspect(f)));

        int w = rowWidth(), x = (width - w) / 2;
        BeeeDraw.textC(c, "Blue frame = ready to use", width / 2, 8, BLUE);
        c.fill(x, 20, x + 60, 36, BeeeTheme.field());
        BeeeDraw.textC(c, "Back", x + 30, 24, BeeeTheme.text());
        if (files.isEmpty()) BeeeDraw.textC(c, "Put files in beee/schematics", width / 2, TOP + 10, 0xFFAAAAAA);

        String selected = Auto.SCHEMATIC.file.get();
        c.enableScissor(x, TOP, x + w, height - 4);
        for (int i = 0; i < files.size(); i++) {
            int y = TOP + i * ROW - (int) scroll;
            String name = files.get(i);
            Info info = checked.get(name);
            c.fill(x, y, x + w, y + ROW - 3, name.equals(selected) ? 0x803D8BFF : 0x60202028);
            if (info != null && info.ok()) BeeeDraw.ring(c, x, y, w, ROW - 3, 0, BLUE);
            BeeeDraw.text(c, BeeeDraw.fit(name, w - 12), x + 6, y + 4, info == null || info.ok() ? 0xFFFFFFFF : 0xFF888888);
            BeeeDraw.text(c, BeeeDraw.fit(info == null ? "Checking..." : info.text(), w - 12), x + 6, y + 15,
                    info != null && !info.ok() ? 0xFFFF7777 : 0xFFAAAAAA);
        }
        c.disableScissor();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        int x = (width - rowWidth()) / 2;
        if (click.x() >= x && click.x() < x + 60 && click.y() >= 20 && click.y() < 36) {
            close();
            return true;
        }
        inList = click.y() >= TOP;
        startY = click.y();
        startScroll = scroll;
        moved = false;
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (Math.abs(click.y() - startY) > 4) moved = true;
        if (moved && inList) scroll = (float) Math.max(0, Math.min(maxScroll(), startScroll + startY - click.y()));
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        int w = rowWidth(), x = (width - w) / 2;
        if (inList && !moved && click.x() >= x && click.x() < x + w) {
            int i = (int) ((click.y() - TOP + scroll) / ROW);
            if (i >= 0 && i < files.size()) {
                Info info = checked.get(files.get(i));
                if (info != null && info.ok()) {
                    Auto.SCHEMATIC.file.set(files.get(i));
                    if (!Auto.SCHEMATIC.isToggled()) Auto.SCHEMATIC.enable();
                    ConfigManager.save();
                    close();
                }
            }
        }
        inList = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll = (float) Math.max(0, Math.min(maxScroll(), scroll - v * ROW));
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
    public boolean shouldPause() {
        return false;
    }
}
