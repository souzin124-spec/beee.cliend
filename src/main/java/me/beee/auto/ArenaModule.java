package me.beee.auto;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import me.beee.api.ActionSetting;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.ColorSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.ConfigManager;
import me.beee.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/** The selected box, the schematic position and the layer filter. Saved in beee/arena.json. */
public final class ArenaModule extends Module {
    /** Everything that must survive a restart. */
    static final class State {
        int[] a, b, origin;
        String file = "";
        int turns;
    }

    public final ChoiceSetting moveWhat = (ChoiceSetting) add(new ChoiceSetting("Move what", "", "Selection",
            () -> List.of("Selection", "Schematic")));
    public final ChoiceSetting layers = (ChoiceSetting) add(new ChoiceSetting("Layers", "", "All",
            () -> List.of("All", "Single", "Up to")));
    public final SliderSetting layer = (SliderSetting) add(new SliderSetting("Layer", "From the bottom", 0, 0, 127, 1));
    public final Setting<Boolean> mistakes = add(new Setting<>("Show wrong blocks", "Purple", true));

    public final ColorSetting frame = (ColorSetting) add(new ColorSetting("Frame color", 40));

    private State state;

    public ArenaModule() {
        super("Arena Selection", "Select an area, move it, pick layers", Category.AUTOMATIC);
        add(new ActionSetting("Set corner 1 (looked-at block)", "", () -> corner(true)));
        add(new ActionSetting("Set corner 2 (looked-at block)", "", () -> corner(false)));
        add(new ActionSetting("Move 1 toward where I look", "", () -> move(1)));
        add(new ActionSetting("Move 1 back", "", () -> move(-1)));
        add(new ActionSetting("Next Layer", "", this::nextLayer));
        add(new ActionSetting("Clear selection", "", () -> {
            state().a = state().b = null;
            save();
        }));
    }

    private static Path file() {
        return ConfigManager.dir().resolve("arena.json");
    }

    State state() {
        if (state == null) {
            try {
                if (Files.isRegularFile(file())) state = new Gson().fromJson(Files.readString(file()), State.class);
            } catch (Exception e) {
                System.err.println("[beee] could not load arena: " + e);
            }
            if (state == null) state = new State();
        }
        return state;
    }

    void save() {
        try {
            Files.createDirectories(ConfigManager.dir());
            Files.writeString(file(), new Gson().toJson(state()));
        } catch (IOException e) {
            System.err.println("[beee] could not save arena: " + e);
        }
    }

    private static BlockPos pos(int[] p) {
        return new BlockPos(p[0], p[1], p[2]);
    }

    /** {min, max} of the selection, or null until both corners are set. */
    public BlockPos[] box() {
        State s = state();
        if (s.a == null || s.b == null) return null;
        BlockPos a = pos(s.a), b = pos(s.b);
        return new BlockPos[]{
                new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
                new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()))};
    }

    /** Layer filter for a height measured from the bottom of the arena or schematic. */
    public boolean shows(int height) {
        int chosen = Math.round(layer.get());
        return switch (layers.get()) {
            case "Single" -> height == chosen;
            case "Up to" -> height <= chosen;
            default -> true;
        };
    }

    /** Steps to the next layer, wrapping to the bottom. From "All" it starts at the bottom. */
    public void nextLayer() {
        BlockPos[] area = Auto.SCHEMATIC.isToggled() ? Auto.SCHEMATIC.bounds() : null;
        if (area == null) area = box();
        int top = area == null ? 127 : Math.min(127, area[1].getY() - area[0].getY());
        int next = Math.round(layer.get()) + 1;
        if (layers.get().equals("All")) {
            layers.set("Single");
            next = 0;
        }
        if (next > top) next = 0;
        layer.set((float) next);
        ConfigManager.save();
        AutoUtil.say("Layer " + (next + 1) + "/" + (top + 1));
    }

    private void corner(boolean first) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        HitResult hit = mc.player.raycast(64, 1, false);
        BlockPos p = hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK
                ? b.getBlockPos() : mc.player.getBlockPos();
        int[] value = {p.getX(), p.getY(), p.getZ()};
        if (first) state().a = value;
        else state().b = value;
        save();
        AutoUtil.say("Corner " + (first ? 1 : 2) + ": " + p.getX() + " " + p.getY() + " " + p.getZ());
    }

    private void move(int amount) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        float pitch = mc.player.getPitch();
        Direction d = pitch > 60 ? Direction.DOWN : pitch < -60 ? Direction.UP : mc.player.getHorizontalFacing();
        boolean selection = moveWhat.get().equals("Selection");
        int[][] targets = selection ? new int[][]{state().a, state().b} : new int[][]{state().origin};
        for (int[] p : targets) {
            if (p == null) continue;
            p[0] += d.getOffsetX() * amount;
            p[1] += d.getOffsetY() * amount;
            p[2] += d.getOffsetZ() * amount;
        }
        save();
    }
}
