package me.beee.auto;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtInt;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Reads vanilla structure .nbt and Litematica .litematic files; writes .nbt. Air is left out. */
final class SchematicFile {
    private static final int LIMIT = 300_000;

    private SchematicFile() {
    }

    /** @param unknown collects block ids this game does not have */
    static Map<BlockPos, BlockState> read(Path path, Set<String> unknown,
            Map<BlockPos, int[]> crafters) throws IOException {
        NbtCompound root = NbtIo.readCompressed(path, NbtSizeTracker.ofUnlimitedBytes());
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        if (path.toString().endsWith(".litematic")) readLitematic(root, out, unknown, crafters);
        else readStructure(root, out, unknown, crafters);
        // Start the schematic at 0 0 0 whatever the file used.
        int x = Integer.MAX_VALUE, y = Integer.MAX_VALUE, z = Integer.MAX_VALUE;
        for (BlockPos p : out.keySet()) {
            x = Math.min(x, p.getX());
            y = Math.min(y, p.getY());
            z = Math.min(z, p.getZ());
        }
        Map<BlockPos, BlockState> shifted = new LinkedHashMap<>();
        for (var e : out.entrySet()) shifted.put(e.getKey().add(-x, -y, -z), e.getValue());
        Map<BlockPos, int[]> moved = new java.util.HashMap<>();
        for (var e : crafters.entrySet()) moved.put(e.getKey().add(-x, -y, -z), e.getValue());
        crafters.clear();
        crafters.putAll(moved);
        return shifted;
    }

    private static void readStructure(NbtCompound root, Map<BlockPos, BlockState> out, Set<String> unknown,
            Map<BlockPos, int[]> crafters) {
        List<BlockState> palette = palette(root.getListOrEmpty("palette"), unknown);
        NbtList blocks = root.getListOrEmpty("blocks");
        for (int i = 0; i < blocks.size() && out.size() < LIMIT; i++) {
            NbtCompound b = blocks.getCompoundOrEmpty(i);
            NbtList p = b.getListOrEmpty("pos");
            int index = b.getInt("state", 0);
            if (index < 0 || index >= palette.size() || palette.get(index).isAir()) continue;
            BlockPos at = new BlockPos(p.getInt(0, 0), p.getInt(1, 0), p.getInt(2, 0));
            out.put(at, palette.get(index));
            b.getCompoundOrEmpty("nbt").getIntArray("disabled_slots").ifPresent(v -> crafters.put(at, v));
        }
    }

    private static void readLitematic(NbtCompound root, Map<BlockPos, BlockState> out, Set<String> unknown,
            Map<BlockPos, int[]> crafters) throws IOException {
        NbtCompound regions = root.getCompoundOrEmpty("Regions");
        for (String name : regions.getKeys()) {
            NbtCompound region = regions.getCompoundOrEmpty(name);
            NbtCompound at = region.getCompoundOrEmpty("Position"), size = region.getCompoundOrEmpty("Size");
            int sx = size.getInt("x", 0), sy = size.getInt("y", 0), sz = size.getInt("z", 0);
            // A negative size means the region grows the other way from its position.
            int ox = at.getInt("x", 0) + Math.min(0, sx + 1);
            int oy = at.getInt("y", 0) + Math.min(0, sy + 1);
            int oz = at.getInt("z", 0) + Math.min(0, sz + 1);
            sx = Math.abs(sx);
            sy = Math.abs(sy);
            sz = Math.abs(sz);
            List<BlockState> palette = palette(region.getListOrEmpty("BlockStatePalette"), unknown);
            long[] data = region.getLongArray("BlockStates").orElse(new long[0]);
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, palette.size() - 1)));
            long volume = (long) sx * sy * sz;
            if (volume > 8_000_000 || volume * bits > data.length * 64L) throw new IOException("bad or huge region");
            long mask = (1L << bits) - 1;
            NbtList tiles = region.getListOrEmpty("TileEntities");
            for (int i = 0; i < tiles.size(); i++) {
                NbtCompound t = tiles.getCompoundOrEmpty(i);
                BlockPos tilePos = new BlockPos(ox + t.getInt("x", 0), oy + t.getInt("y", 0), oz + t.getInt("z", 0));
                t.getIntArray("disabled_slots").ifPresent(v -> crafters.put(tilePos, v));
            }
            for (int i = 0; i < volume && out.size() < LIMIT; i++) {
                long bit = (long) i * bits;
                int word = (int) (bit >>> 6), shift = (int) (bit & 63);
                long value = data[word] >>> shift;
                if (shift + bits > 64) value |= data[word + 1] << (64 - shift);
                int index = (int) (value & mask);
                if (index >= palette.size() || palette.get(index).isAir()) continue;
                out.put(new BlockPos(ox + i % sx, oy + i / (sx * sz), oz + (i / sx) % sz), palette.get(index));
            }
        }
    }

    private static List<BlockState> palette(NbtList list, Set<String> unknown) {
        List<BlockState> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompoundOrEmpty(i);
            Identifier id = Identifier.of(entry.getString("Name", "minecraft:air"));
            if (!Registries.BLOCK.containsId(id)) unknown.add(id.toString());
            Block block = Registries.BLOCK.get(id);
            BlockState state = block.getDefaultState();
            NbtCompound props = entry.getCompoundOrEmpty("Properties");
            for (String key : props.getKeys()) {
                Property<?> p = block.getStateManager().getProperty(key);
                if (p != null) state = with(state, p, props.getString(key, ""));
            }
            out.add(state);
        }
        return out;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> p, String value) {
        return p.parse(value).map(v -> state.with(p, v)).orElse(state);
    }

    private static <T extends Comparable<T>> String name(BlockState state, Property<T> p) {
        return p.name(state.get(p));
    }

    /** Saves the blocks of a box as a vanilla structure file. */
    static void write(World world, BlockPos min, BlockPos max, Path path) throws IOException {
        List<BlockState> palette = new ArrayList<>();
        NbtList blocks = new NbtList();
        for (BlockPos p : BlockPos.iterate(min, max)) {
            BlockState state = world.getBlockState(p);
            if (state.isAir()) continue;
            int index = palette.indexOf(state);
            if (index < 0) {
                index = palette.size();
                palette.add(state);
            }
            NbtCompound b = new NbtCompound();
            NbtList at = new NbtList();
            at.add(NbtInt.of(p.getX() - min.getX()));
            at.add(NbtInt.of(p.getY() - min.getY()));
            at.add(NbtInt.of(p.getZ() - min.getZ()));
            b.put("pos", at);
            b.putInt("state", index);
            blocks.add(b);
        }
        NbtList entries = new NbtList();
        for (BlockState state : palette) {
            NbtCompound entry = new NbtCompound(), props = new NbtCompound();
            entry.putString("Name", Registries.BLOCK.getId(state.getBlock()).toString());
            for (Property<?> p : state.getProperties()) props.putString(p.getName(), name(state, p));
            entry.put("Properties", props);
            entries.add(entry);
        }
        NbtList size = new NbtList();
        size.add(NbtInt.of(max.getX() - min.getX() + 1));
        size.add(NbtInt.of(max.getY() - min.getY() + 1));
        size.add(NbtInt.of(max.getZ() - min.getZ() + 1));
        NbtCompound root = new NbtCompound();
        root.put("size", size);
        root.put("palette", entries);
        root.put("blocks", blocks);
        NbtIo.writeCompressed(root, path);
    }
}
