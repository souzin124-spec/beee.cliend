package me.beee.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import me.beee.api.Category;
import me.beee.api.ColorSetting;
import me.beee.api.ListSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;

/** Scans a few chunks per tick around the player so large ranges do not stall the game. */
public final class BlockEspModule extends Module {
    private static final int CHUNKS_PER_TICK = 3, MAX_PER_CHUNK = 256;

    public final ListSetting blocks = (ListSetting) add(new ListSetting("Blocks",
            Set.of("minecraft:diamond_ore", "minecraft:deepslate_diamond_ore", "minecraft:ancient_debris"),
            BlockEspModule::ids, id -> Registries.BLOCK.get(Identifier.of(id)).getName().getString()));
    public final ColorSetting color = (ColorSetting) add(new ColorSetting("Color", 180));
    public final Setting<Boolean> tracers = add(new Setting<>("Tracers", "", false));
    public final SliderSetting radius = (SliderSetting) add(new SliderSetting("Chunk radius", "", 3, 1, 8, 1));
    public final SliderSetting limit = (SliderSetting) add(new SliderSetting("Max shown", "", 60, 10, 200, 10));

    private final Map<Long, List<BlockPos>> found = new HashMap<>();
    private List<BlockPos> visible = List.of();
    private Set<String> scannedFor;
    private Object world;
    private int cursor;

    public BlockEspModule() {
        super("Block ESP", "Selected blocks through walls", Category.PLAYER);
    }

    private static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (Block b : Registries.BLOCK) out.add(Registries.BLOCK.getId(b).toString());
        out.sort(null);
        return out;
    }

    public List<BlockPos> visible() {
        return visible;
    }

    @Override
    public void onDisable() {
        clear();
    }

    private void clear() {
        found.clear();
        visible = List.of();
        cursor = 0;
    }

    public void tick(MinecraftClient mc) {
        if (!isToggled() || mc.world == null || mc.player == null) return;
        if (world != mc.world || scannedFor != blocks.get()) {
            clear();
            world = mc.world;
            scannedFor = blocks.get();
        }
        Set<Block> wanted = new HashSet<>();
        for (String id : blocks.get()) wanted.add(Registries.BLOCK.get(Identifier.of(id)));
        wanted.removeIf(b -> b.getDefaultState().isAir());

        int r = Math.round(radius.get()), side = 2 * r + 1;
        int px = mc.player.getBlockX() >> 4, pz = mc.player.getBlockZ() >> 4;
        for (int i = 0; i < CHUNKS_PER_TICK && !wanted.isEmpty(); i++) {
            int n = Math.floorMod(cursor++, side * side);
            int cx = px + n % side - r, cz = pz + n / side - r;
            long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
            Chunk chunk = mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk == null) {
                found.remove(key);
                continue;
            }
            found.put(key, scan(chunk, cx, cz, mc.world.getBottomSectionCoord(), wanted));
        }
        if (cursor % 2 == 0 || visible.isEmpty()) {
            found.keySet().removeIf(k -> Math.abs((int) (k >> 32) - px) > r || Math.abs((int) (long) k - pz) > r);
            BlockPos here = mc.player.getBlockPos();
            visible = found.values().stream().flatMap(List::stream)
                    .sorted(Comparator.comparingDouble((BlockPos p) -> p.getSquaredDistance(here)))
                    .limit(Math.round(limit.get())).toList();
        }
    }

    private static List<BlockPos> scan(Chunk chunk, int cx, int cz, int bottom, Set<Block> wanted) {
        List<BlockPos> out = new ArrayList<>();
        ChunkSection[] sections = chunk.getSectionArray();
        for (int s = 0; s < sections.length; s++) {
            ChunkSection section = sections[s];
            if (section.isEmpty() || !section.hasAny(state -> wanted.contains(state.getBlock()))) continue;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (!wanted.contains(state.getBlock())) continue;
                        out.add(new BlockPos((cx << 4) + x, ((bottom + s) << 4) + y, (cz << 4) + z));
                        if (out.size() >= MAX_PER_CHUNK) return out;
                    }
                }
            }
        }
        return out;
    }
}
