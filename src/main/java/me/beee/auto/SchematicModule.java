package me.beee.auto;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.beee.api.ActionSetting;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.ColorSetting;
import me.beee.api.SliderSetting;
import me.beee.module.ConfigManager;
import me.beee.module.Module;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;

/** Loads a schematic and keeps track of which blocks are still missing or wrong. */
public final class SchematicModule extends Module {
    public final ChoiceSetting file = (ChoiceSetting) add(new ChoiceSetting("File", "Tap to change", "none",
            SchematicModule::files));
    public final ColorSetting frame = (ColorSetting) add(new ColorSetting("Frame color", 215));
    public final SliderSetting shown = (SliderSetting) add(new SliderSetting("Outlines shown", "", 100, 20, 400, 20));

    private Map<BlockPos, BlockState> blocks = Map.of();
    private String loaded;
    private int turns, ticks;
    private List<BlockPos> missing = List.of(), wrong = List.of();

    public SchematicModule() {
        super("Schematic", "Shows a build as outlines", Category.AUTOMATIC);
        add(new ActionSetting("Choose from list", "", () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.setScreen(new SchematicPickerScreen(mc.currentScreen));
        }));
        add(new ActionSetting("Place at my feet", "", this::placeHere));
        add(new ActionSetting("Rotate 90°", "", () -> {
            Auto.ARENA.state().turns = (Auto.ARENA.state().turns + 1) % 4;
            Auto.ARENA.save();
        }));
        add(new ActionSetting("Save selection as file", "", this::saveSelection));
        add(new ActionSetting("Open folder", "", () -> Util.getOperatingSystem().open(folder().toFile())));
        add(new ActionSetting("Reload file", "", () -> loaded = null));
    }

    static Path folder() {
        Path p = ConfigManager.dir().resolve("schematics");
        try {
            Files.createDirectories(p);
        } catch (IOException e) {
            System.err.println("[beee] cannot create " + p + ": " + e);
        }
        return p;
    }

    static List<String> files() {
        try (var s = Files.list(folder())) {
            return s.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".nbt") || n.endsWith(".litematic")).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private void placeHere() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        BlockPos p = mc.player.getBlockPos();
        Auto.ARENA.state().origin = new int[]{p.getX(), p.getY(), p.getZ()};
        Auto.ARENA.save();
    }

    private void saveSelection() {
        MinecraftClient mc = MinecraftClient.getInstance();
        BlockPos[] box = Auto.ARENA.box();
        if (mc.world == null || box == null) {
            AutoUtil.say("Set both corners in Arena Selection first");
            return;
        }
        long volume = (long) (box[1].getX() - box[0].getX() + 1) * (box[1].getY() - box[0].getY() + 1)
                * (box[1].getZ() - box[0].getZ() + 1);
        if (volume > 200_000) {
            AutoUtil.say("Selection too large to save");
            return;
        }
        String name = "selection-" + System.currentTimeMillis() / 1000 + ".nbt";
        try {
            SchematicFile.write(mc.world, box[0], box[1], folder().resolve(name));
            file.set(name);
            AutoUtil.say("Saved " + name);
        } catch (IOException e) {
            AutoUtil.say("Save failed: " + e.getMessage());
        }
    }

    private void load() {
        String key = file.get() + "#" + Auto.ARENA.state().turns;
        if (key.equals(loaded)) return;
        loaded = key;
        turns = Auto.ARENA.state().turns;
        blocks = Map.of();
        extent = null;
        if (!files().contains(file.get())) return;
        try {
            Map<BlockPos, BlockState> raw = SchematicFile.read(folder().resolve(file.get()), new HashSet<>());
            BlockRotation rotation = BlockRotation.values()[turns];
            Map<BlockPos, BlockState> turned = new LinkedHashMap<>();
            for (var e : raw.entrySet()) turned.put(e.getKey().rotate(rotation), e.getValue().rotate(rotation));
            blocks = turned;
            measure();
            AutoUtil.say("Loaded " + blocks.size() + " blocks");
        } catch (Exception e) {
            AutoUtil.say("Could not load: " + e.getMessage());
        }
    }

    /** Smallest and largest offset of the loaded schematic, after rotation. */
    private BlockPos[] extent;

    private void measure() {
        if (blocks.isEmpty()) return;
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (BlockPos p : blocks.keySet()) {
            x0 = Math.min(x0, p.getX());
            y0 = Math.min(y0, p.getY());
            z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX());
            y1 = Math.max(y1, p.getY());
            z1 = Math.max(z1, p.getZ());
        }
        extent = new BlockPos[]{new BlockPos(x0, y0, z0), new BlockPos(x1, y1, z1)};
    }

    /** {min, max} world blocks covered by the placed schematic, or null. */
    public BlockPos[] bounds() {
        int[] o = Auto.ARENA.state().origin;
        if (o == null || extent == null) return null;
        return new BlockPos[]{extent[0].add(o[0], o[1], o[2]), extent[1].add(o[0], o[1], o[2])};
    }

    /** The block wanted at a world position, honouring the layer filter, or null. */
    BlockState wanted(BlockPos world) {
        int[] o = Auto.ARENA.state().origin;
        if (!isToggled() || o == null) return null;
        BlockPos local = world.add(-o[0], -o[1], -o[2]);
        return Auto.ARENA.shows(local.getY()) ? blocks.get(local) : null;
    }

    public List<BlockPos> missing() { return missing; }
    public List<BlockPos> wrong() { return wrong; }

    public void tick(MinecraftClient mc) {
        if (!isToggled() || mc.world == null || mc.player == null) return;
        load();
        if (ticks++ % 5 != 0) return;
        int[] o = Auto.ARENA.state().origin;
        List<BlockPos> gaps = new ArrayList<>(), mistakes = new ArrayList<>();
        if (o != null) {
            BlockPos here = mc.player.getBlockPos();
            for (var e : blocks.entrySet()) {
                BlockPos p = e.getKey().add(o[0], o[1], o[2]);
                if (!Auto.ARENA.shows(e.getKey().getY()) || p.getSquaredDistance(here) > 24 * 24) continue;
                BlockState real = mc.world.getBlockState(p);
                if (real.isReplaceable()) gaps.add(p);
                else if (!Placement.matches(real, e.getValue())) mistakes.add(p);
            }
            Comparator<BlockPos> near = Comparator.comparingDouble((BlockPos p) -> p.getSquaredDistance(here));
            gaps.sort(near);
            mistakes.sort(near);
        }
        int max = Math.round(shown.get());
        missing = List.copyOf(gaps.subList(0, Math.min(max, gaps.size())));
        wrong = List.copyOf(mistakes.subList(0, Math.min(max, mistakes.size())));
    }
}
