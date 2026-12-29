package me.beee.auto;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.registry.RegistryKey;

/**
 * Creative paste, spread over ticks. Singleplayer writes to the integrated server;
 * on a server it sends /setblock, which needs operator permission.
 */
final class SchematicPaster {
    private static final int LOCAL_PER_TICK = 2000, COMMANDS_PER_TICK = 5;

    private List<Map.Entry<BlockPos, BlockState>> queue;
    private BlockPos origin;
    private Object world;
    private int next;

    boolean running() {
        return queue != null;
    }

    void start(MinecraftClient mc, List<Map.Entry<BlockPos, BlockState>> entries, BlockPos at) {
        // Bottom up, so supports exist before what rests on them.
        queue = entries.stream()
                .sorted(Comparator.comparingInt((Map.Entry<BlockPos, BlockState> e) -> e.getKey().getY()))
                // Natural leaves (persistent=false) decay after pasting without a log nearby.
                .map(e -> e.getValue().contains(Properties.PERSISTENT)
                        ? Map.entry(e.getKey(), e.getValue().with(Properties.PERSISTENT, true)) : e)
                .toList();
        origin = at;
        world = mc.world;
        next = 0;
        AutoUtil.say("Pasting " + queue.size() + " blocks");
    }

    void stop(String message) {
        queue = null;
        AutoUtil.say(message);
    }

    void tick(MinecraftClient mc) {
        if (queue == null) return;
        if (mc.world != world || mc.player == null || !mc.player.isCreative()) {
            stop("Paste cancelled");
            return;
        }
        if (mc.isPaused()) return;
        MinecraftServer server = mc.getServer();
        int end = Math.min(queue.size(), next + (server != null ? LOCAL_PER_TICK : COMMANDS_PER_TICK));
        var slice = queue.subList(next, end);
        if (server != null) {
            RegistryKey<World> key = mc.world.getRegistryKey();
            BlockPos at = origin;
            server.execute(() -> {
                ServerWorld target = server.getWorld(key);
                if (target == null) return;
                for (var e : slice) {
                    target.setBlockState(at.add(e.getKey()), e.getValue(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
                }
            });
        } else {
            for (var e : slice) {
                BlockPos p = origin.add(e.getKey());
                mc.player.networkHandler.sendChatCommand("setblock " + p.getX() + " " + p.getY() + " " + p.getZ()
                        + " " + BlockArgumentParser.stringifyBlockState(e.getValue()) + " strict");
            }
        }
        next = end;
        if (next >= queue.size()) stop("Paste done");
    }
}
