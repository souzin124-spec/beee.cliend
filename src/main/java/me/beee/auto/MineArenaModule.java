package me.beee.auto;

import java.util.List;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Mines the selected arena from the top down, optionally walking to what is left. */
public final class MineArenaModule extends Module {
    private static final long MAX_VOLUME = 200_000;

    public final ChoiceSetting mode = (ChoiceSetting) add(new ChoiceSetting("Pickaxe", "", "Normal",
            () -> List.of("Normal", "3x3")));
    public final Setting<Boolean> walk = add(new Setting<>("Walk to blocks", "", true));
    public final SliderSetting turnSpeed = (SliderSetting) add(new SliderSetting("Turn speed", "Degrees per second", 360, 90, 1440, 30));

    private BlockPos target, goal;
    private boolean breaking, walking;
    private int ticks;

    public MineArenaModule() {
        super("Mine Arena", "Mines the selected area", Category.AUTOMATIC);
    }

    @Override
    public boolean persistent() {
        return false;
    }

    /** While true the game must not cancel our block breaking. */
    public boolean breaking() {
        return breaking;
    }

    @Override
    public void onEnable() {
        BlockPos[] box = Auto.ARENA.box();
        if (box == null) {
            AutoUtil.say("Set both corners in Arena Selection first");
            disable();
        } else if ((long) (box[1].getX() - box[0].getX() + 1) * (box[1].getY() - box[0].getY() + 1)
                * (box[1].getZ() - box[0].getZ() + 1) > MAX_VOLUME) {
            AutoUtil.say("Selection too large");
            disable();
        }
        goal = null;
        ticks = 0;
    }

    @Override
    public void onDisable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        stopBreaking(mc);
        stopWalking(mc);
    }

    private void stopBreaking(MinecraftClient mc) {
        if (breaking && mc.interactionManager != null) mc.interactionManager.cancelBlockBreaking();
        breaking = false;
        target = null;
    }

    private void stopWalking(MinecraftClient mc) {
        if (!walking) return;
        mc.options.forwardKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        walking = false;
    }

    private static boolean minable(MinecraftClient mc, BlockPos p) {
        BlockState s = mc.world.getBlockState(p);
        return !s.isAir() && s.getFluidState().isEmpty() && s.getHardness(mc.world, p) >= 0;
    }

    private static boolean lava(MinecraftClient mc, BlockPos p) {
        return mc.world.getFluidState(p).isIn(FluidTags.LAVA);
    }

    /** Refuses blocks that would open lava or a deep hole under your feet. */
    private static boolean dangerous(MinecraftClient mc, BlockPos p) {
        for (Direction d : Direction.values()) {
            if (d != Direction.DOWN && lava(mc, p.offset(d))) return true;
        }
        if (!p.equals(mc.player.getBlockPos().down())) return false;
        for (int i = 1; i <= 3; i++) {
            if (lava(mc, p.down(i))) return true;
            if (!mc.world.getBlockState(p.down(i)).isReplaceable()) return false;
        }
        return true;
    }

    private static boolean inside(BlockPos[] box, BlockPos p) {
        return p.getX() >= box[0].getX() && p.getX() <= box[1].getX() && p.getY() >= box[0].getY()
                && p.getY() <= box[1].getY() && p.getZ() >= box[0].getZ() && p.getZ() <= box[1].getZ();
    }

    /** The visible face of a block within reach, or null. */
    private static BlockHitResult sight(MinecraftClient mc, BlockPos p) {
        Vec3d eye = mc.player.getEyePos();
        boolean wide = Auto.MINE.mode.get().equals("3x3");
        // A wide pickaxe must hit the top face, so the 3x3 stays in one layer.
        Vec3d point = new Vec3d(p.getX() + 0.5, p.getY() + (wide ? 0.99 : 0.5), p.getZ() + 0.5);
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, point, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(p)
                || eye.distanceTo(hit.getPos()) > mc.player.getBlockInteractionRange()
                || wide && hit.getSide() != Direction.UP) return null;
        return hit;
    }

    /** How many blocks one hit would break, or 0 if this one must not be hit. */
    private int value(MinecraftClient mc, BlockPos[] box, BlockPos p) {
        if (!minable(mc, p) || !Auto.ARENA.shows(p.getY() - box[0].getY()) || dangerous(mc, p)) return 0;
        if (!mode.get().equals("3x3")) return 1;
        int n = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos q = p.add(x, 0, z);
                if (!inside(box, q) || dangerous(mc, q)) return 0; // never break outside the arena
                if (minable(mc, q)) n++;
            }
        }
        return n;
    }

    private BlockPos reachable(MinecraftClient mc, BlockPos[] box) {
        BlockPos best = null;
        double bestScore = -Double.MAX_VALUE;
        BlockPos here = BlockPos.ofFloored(mc.player.getEyePos());
        for (BlockPos p : BlockPos.iterateOutwards(here, 6, 6, 6)) {
            if (!inside(box, p)) continue;
            int n = value(mc, box, p);
            if (n == 0) continue;
            double score = p.getY() * 1000.0 + n * 100 - p.getSquaredDistance(here);
            if (score > bestScore && sight(mc, p) != null) {
                best = p.toImmutable();
                bestScore = score;
            }
        }
        return best;
    }

    /** Nearest block of the highest unfinished layer. */
    private BlockPos next(MinecraftClient mc, BlockPos[] box) {
        for (int y = box[1].getY(); y >= box[0].getY(); y--) {
            BlockPos best = null;
            double bestDistance = Double.MAX_VALUE;
            for (int x = box[0].getX(); x <= box[1].getX(); x++) {
                for (int z = box[0].getZ(); z <= box[1].getZ(); z++) {
                    BlockPos p = new BlockPos(x, y, z);
                    double d = p.getSquaredDistance(mc.player.getBlockPos());
                    if (d < bestDistance && value(mc, box, p) > 0) {
                        best = p;
                        bestDistance = d;
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    public void tick(MinecraftClient mc) {
        if (!isToggled()) return;
        BlockPos[] box = Auto.ARENA.box();
        if (mc.player == null || mc.world == null || !mc.player.isAlive() || box == null) {
            disable();
            return;
        }
        if (!AutoUtil.ready(mc)) {
            stopBreaking(mc);
            stopWalking(mc);
            return;
        }
        ClientPlayerEntity player = mc.player;
        if (target != null && (value(mc, box, target) == 0 && !minable(mc, target) || sight(mc, target) == null)) {
            stopBreaking(mc);
        }
        if (target == null) target = reachable(mc, box);

        if (target == null) {
            if (ticks++ % 20 == 0) {
                goal = next(mc, box);
                if (goal == null) {
                    AutoUtil.say("Done. Anything left is unbreakable, unsafe or out of 3x3 reach");
                    disable();
                    return;
                }
            }
            approach(mc);
            return;
        }
        stopWalking(mc);
        BlockHitResult hit = sight(mc, target);
        if (hit == null || !AutoUtil.turn(player, hit.getPos(), turnSpeed.get())) return;

        BlockState state = mc.world.getBlockState(target);
        boolean keepWide = mode.get().equals("3x3") && state.isIn(BlockTags.PICKAXE_MINEABLE);
        if (Auto.TOOL.isToggled() && !keepWide) Auto.TOOL.select(player, state);
        if (AutoToolModule.worn(player.getMainHandStack())) {
            AutoUtil.say("Tool nearly broken, stopped");
            disable();
            return;
        }
        breaking = true;
        if (mc.interactionManager.updateBlockBreakingProgress(target, hit.getSide())) {
            player.swingHand(Hand.MAIN_HAND);
        }
    }

    /** Plain straight-line walking that stops at lava and long drops. */
    private void approach(MinecraftClient mc) {
        if (!walk.get() || goal == null) {
            stopWalking(mc);
            return;
        }
        ClientPlayerEntity p = mc.player;
        double dx = goal.getX() + 0.5 - p.getX(), dz = goal.getZ() + 0.5 - p.getZ();
        double length = Math.hypot(dx, dz);
        if (length < 1) {
            stopWalking(mc);
            return;
        }
        BlockPos ahead = BlockPos.ofFloored(p.getX() + dx / length, p.getY(), p.getZ() + dz / length);
        boolean floor = false, danger = lava(mc, ahead);
        for (int i = 1; i <= 3 && !floor && !danger; i++) {
            danger = lava(mc, ahead.down(i));
            floor = !mc.world.getBlockState(ahead.down(i)).getCollisionShape(mc.world, ahead.down(i)).isEmpty();
        }
        AutoUtil.turn(p, new Vec3d(goal.getX() + 0.5, p.getEyeY(), goal.getZ() + 0.5), turnSpeed.get());
        if (danger || !floor) {
            stopWalking(mc);
            return;
        }
        walking = true;
        mc.options.forwardKey.setPressed(true);
        mc.options.jumpKey.setPressed(p.horizontalCollision);
    }
}
