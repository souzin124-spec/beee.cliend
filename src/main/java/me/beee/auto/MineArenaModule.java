package me.beee.auto;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.block.BlockState;
import net.minecraft.block.FallingBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Mines the selected arena from the top down, optionally walking to what is left. */
public final class MineArenaModule extends Module {
    private static final long MAX_VOLUME = 200_000;
    private static final int MAX_NODES = 2000, MAX_SCAFFOLD = 64, IDLE_LIMIT = 20 * 60;
    private static final long FOREVER = Long.MAX_VALUE;

    public final ChoiceSetting mode = (ChoiceSetting) add(new ChoiceSetting("Pickaxe", "", "Normal",
            () -> List.of("Normal", "3x3")));
    public final Setting<Boolean> walk = add(new Setting<>("Walk to blocks", "", true));
    public final SliderSetting turnSpeed = (SliderSetting) add(new SliderSetting("Turn speed", "Degrees per second", 360, 90, 1440, 30));
    public final Setting<Boolean> scaffold = add(new Setting<>("Place blocks under feet", "When falling or stuck", true));

    public final SliderSetting minDurability = (SliderSetting) add(new SliderSetting("Pickaxe reserve", "Durability left", 20, 10, 30, 1));

    private BlockPos target, goal, anchor, pillarBase;
    private Direction targetSide;
    private Deque<BlockPos> path;
    private boolean breaking, walking, cleanup, approaching;
    private int targetTicks, targetLimit, stall, pillarTicks, placed, clutches;
    private int savedSlot = -1, pickSlot = -1;
    private long time, lastProgress, nextPlan;
    private double closest;
    private final Map<BlockPos, Integer> fails = new HashMap<>(), broken = new HashMap<>();
    private final Map<BlockPos, Long> skipUntil = new HashMap<>();
    private final Set<BlockPos> temporary = new HashSet<>();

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
            return;
        }
        if ((long) (box[1].getX() - box[0].getX() + 1) * (box[1].getY() - box[0].getY() + 1)
                * (box[1].getZ() - box[0].getZ() + 1) > MAX_VOLUME) {
            AutoUtil.say("Selection too large");
            disable();
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        pickSlot = mc.player != null && mc.player.getMainHandStack().isIn(ItemTags.PICKAXES)
                ? mc.player.getInventory().getSelectedSlot() : -1;
        goal = anchor = pillarBase = null;
        path = null;
        cleanup = false;
        placed = clutches = 0;
        time = lastProgress = nextPlan = 0;
        fails.clear();
        broken.clear();
        skipUntil.clear();
        temporary.clear();
    }

    @Override
    public void onDisable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        stopBreaking(mc);
        stopWalking(mc);
        restoreSlot(mc);
        pillarBase = null;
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

    private void restoreSlot(MinecraftClient mc) {
        if (savedSlot >= 0 && mc.player != null) mc.player.getInventory().setSelectedSlot(savedSlot);
        savedSlot = -1;
    }

    private boolean wide() {
        return mode.get().equals("3x3");
    }

    // ---- what may be mined ----

    private static boolean minable(MinecraftClient mc, BlockPos p) {
        BlockState s = mc.world.getBlockState(p);
        return !s.isAir() && s.getFluidState().isEmpty() && s.getHardness(mc.world, p) >= 0;
    }

    private static boolean lava(MinecraftClient mc, BlockPos p) {
        return mc.world.getFluidState(p).isIn(FluidTags.LAVA);
    }

    private static boolean passable(MinecraftClient mc, BlockPos p) {
        return !lava(mc, p) && mc.world.getBlockState(p).getCollisionShape(mc.world, p).isEmpty();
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

    /** How many blocks a hit on this face would break, or 0 if it must not be hit. */
    private int value(MinecraftClient mc, BlockPos[] box, BlockPos p, Direction side) {
        if (!minable(mc, p) || !Auto.ARENA.shows(p.getY() - box[0].getY()) || dangerous(mc, p)) return 0;
        if (!wide()) return 1;
        int n = 0;
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                // The 3x3 lies in the plane of the face that was clicked.
                BlockPos q = switch (side.getAxis()) {
                    case Y -> p.add(a, 0, b);
                    case X -> p.add(0, a, b);
                    case Z -> p.add(a, b, 0);
                };
                if (!minable(mc, q)) continue; // air or fluid: nothing to protect
                if (!inside(box, q) || !Auto.ARENA.shows(q.getY() - box[0].getY()) || dangerous(mc, q)) return 0;
                if (q.equals(p) || mc.world.getBlockState(q).isIn(BlockTags.PICKAXE_MINEABLE)) n++;
            }
        }
        return n;
    }

    private boolean skipped(BlockPos p) {
        return skipUntil.getOrDefault(p, 0L) > time || !cleanup && temporary.contains(p);
    }

    /** One retry after ten seconds, then the position is given up. */
    private void fail(BlockPos p) {
        if (p == null) return;
        int n = fails.merge(p, 1, Integer::sum);
        skipUntil.put(p, n >= 2 ? FOREVER : time + 200);
    }

    // ---- aiming ----

    private BlockHitResult sight(MinecraftClient mc, BlockPos p, Direction side) {
        return trace(mc, mc.player.getEyePos(), p, side, mc.player.getBlockInteractionRange());
    }

    /** Shared by mining and goal search, so a chosen goal really is hittable. */
    private BlockHitResult trace(MinecraftClient mc, Vec3d eye, BlockPos p, Direction side, double reach) {
        Vec3d point = Vec3d.ofCenter(p);
        point = point.add(side.getOffsetX() * 0.49, side.getOffsetY() * 0.49, side.getOffsetZ() * 0.49);
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, point, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(p)
                || eye.distanceTo(hit.getPos()) > reach || hit.getSide() != side) return null;
        return hit;
    }

    /** Picks the best hit. 3x3: most blocks, then side faces, then higher, then nearer. */
    private boolean acquire(MinecraftClient mc, BlockPos[] box) {
        BlockPos here = BlockPos.ofFloored(mc.player.getEyePos());
        Vec3d eye = mc.player.getEyePos();
        double reach = mc.player.getBlockInteractionRange() + 1;
        double bestScore = -Double.MAX_VALUE;
        for (BlockPos p : BlockPos.iterateOutwards(here, 6, 6, 6)) {
            if (eye.squaredDistanceTo(Vec3d.ofCenter(p)) > reach * reach
                    || !inside(box, p) || skipped(p) || !minable(mc, p)) continue;
            for (Direction side : Direction.values()) {
                // Skip faces pointing away from the eye before the costly checks.
                Vec3d out = eye.subtract(Vec3d.ofCenter(p));
                if (out.x * side.getOffsetX() + out.y * side.getOffsetY() + out.z * side.getOffsetZ() <= 0.5) continue;
                int n = value(mc, box, p, side);
                if (n == 0) continue;
                double near = p.getSquaredDistance(here);
                double score = wide()
                        ? n * 1000 + (side.getAxis().isHorizontal() ? 500 : 0) + (p.getY() - here.getY()) * 20 - near
                        : p.getY() * 1000.0 + 100 - near;
                if (score <= bestScore) continue;
                BlockHitResult hit = sight(mc, p, side);
                if (hit == null) continue;
                target = p.toImmutable();
                targetSide = side;
                bestScore = score;
            }
        }
        if (target == null) return false;
        targetTicks = targetLimit = 0;
        return true;
    }

    // ---- main loop ----

    public void tick(MinecraftClient mc) {
        if (!isToggled()) return;
        BlockPos[] box = Auto.ARENA.box();
        if (mc.player == null || mc.world == null || !mc.player.isAlive() || box == null) {
            disable();
            return;
        }
        time++;
        if (!AutoUtil.ready(mc)) {
            stopBreaking(mc);
            stopWalking(mc);
            lastProgress = time;
            return;
        }
        // Without auto walking nothing moves you, so waiting is harmless.
        if (walk.get() && time - lastProgress > IDLE_LIMIT + targetLimit) {
            AutoUtil.say("No progress for 60 s, stopped");
            disable();
            return;
        }
        ClientPlayerEntity player = mc.player;
        if (pillarBase != null) {
            pillar(mc);
            return;
        }
        boolean airborne = !player.isOnGround() && !player.isTouchingWater() && !player.isClimbing()
                && !player.getAbilities().flying;
        if (airborne) {
            stopBreaking(mc); // mining in the air is very slow and the aim keeps changing
            if (player.getVelocity().y < 0 && player.fallDistance > 1.3) fall(mc);
            else if (walking) follow(mc);
            return;
        }
        clutches = 0;
        restoreSlot(mc);

        if (target != null) {
            if (!minable(mc, target)) {
                // A block that keeps coming back is protected by the server.
                if (broken.merge(target, 1, Integer::sum) >= 3) skipUntil.put(target, FOREVER);
                else lastProgress = time;
                stopBreaking(mc);
            } else if (value(mc, box, target, targetSide) == 0 || sight(mc, target, targetSide) == null) {
                stopBreaking(mc);
            } else if (++targetTicks > (targetLimit > 0 ? targetLimit : 60)) {
                fail(target);
                stopBreaking(mc);
            }
        }
        if (target == null) {
            // A block already in reach beats finishing the walk.
            if (!acquire(mc, box)) {
                if (path != null && !path.isEmpty()) follow(mc);
                else travel(mc, box);
                return;
            }
        }
        mine(mc);
    }

    private void mine(MinecraftClient mc) {
        stopWalking(mc);
        path = null;
        goal = null;
        ClientPlayerEntity player = mc.player;
        BlockHitResult aim = sight(mc, target, targetSide);
        if (aim == null) return;
        // The server only knows the look sent this tick, so check it before turning further.
        HitResult look = player.raycast(player.getBlockInteractionRange(), 1, false);
        AutoUtil.turn(player, aim.getPos(), turnSpeed.get());
        if (!(look instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !hit.getBlockPos().equals(target) || wide() && hit.getSide() != targetSide) return;

        BlockState state = mc.world.getBlockState(target);
        boolean keepWide = wide() && state.isIn(BlockTags.PICKAXE_MINEABLE);
        if (keepWide && pickSlot >= 0 && !player.getMainHandStack().isIn(ItemTags.PICKAXES)
                && player.getInventory().getStack(pickSlot).isIn(ItemTags.PICKAXES)) {
            player.getInventory().setSelectedSlot(pickSlot);
        }
        if (Auto.TOOL.isToggled() && !keepWide) Auto.TOOL.select(player, state);
        if (AutoToolModule.worn(player.getMainHandStack())) {
            AutoUtil.say("Tool durability at reserve, stopped");
            disable();
            return;
        }
        if (targetLimit == 0) {
            float delta = state.calcBlockBreakingDelta(player, mc.world, target);
            targetLimit = (int) Math.min(1200, Math.ceil(1 / Math.max(delta, 0.0001f)) * 3) + 40;
        }
        breaking = true;
        if (mc.interactionManager.updateBlockBreakingProgress(target, hit.getSide())) {
            player.swingHand(Hand.MAIN_HAND);
        }
    }

    // ---- moving ----

    /** Called only when there is no path left and nothing is in reach. */
    private void travel(MinecraftClient mc, BlockPos[] box) {
        stopWalking(mc);
        // Arrived at a mining spot, yet the goal still cannot be hit.
        if (goal != null && !approaching && minable(mc, goal)) fail(goal);
        goal = null;
        path = null;
        if (time < nextPlan) return;
        nextPlan = time + 10;
        plan(mc, box);
    }

    /** Takes the shortest walk to any spot with a real line of sight, preferring the top layers. */
    private void plan(MinecraftClient mc, BlockPos[] box) {
        BlockPos rest = remaining(mc, box);
        if (rest == null) {
            finishOrWait(mc, box);
            return;
        }
        if (!walk.get()) return;
        BlockPos start = mc.player.getBlockPos();
        Map<BlockPos, BlockPos> nodes = explore(mc, box, start);
        BlockPos lowGoal = null, lowNode = null;
        for (BlockPos node : nodes.keySet()) { // breadth-first order: nearest first
            BlockPos hit = goalFrom(mc, box, node, rest.getY() - 2);
            if (hit != null) {
                setPath(nodes, node, hit, false);
                return;
            }
            if (lowGoal == null) {
                lowGoal = goalFrom(mc, box, node, box[0].getY());
                lowNode = node;
            }
        }
        if (lowGoal != null) {
            setPath(nodes, lowNode, lowGoal, false);
            return;
        }
        // Nothing reachable: walk closer to one fixed block, then build up.
        if (anchor == null || skipped(anchor) || !minable(mc, anchor)) anchor = rest;
        BlockPos near = start;
        for (BlockPos node : nodes.keySet()) {
            if (flat(node, anchor) < flat(near, anchor) - 0.5) near = node;
        }
        if (!near.equals(start)) setPath(nodes, near, anchor, true);
        else if (!(anchor.getY() > start.getY() && startPillar(mc))) fail(anchor);
    }

    /** Highest block at or above minY that can be hit while standing on node, or null. */
    private BlockPos goalFrom(MinecraftClient mc, BlockPos[] box, BlockPos node, int minY) {
        for (int y = Math.min(box[1].getY(), node.getY() + 5); y >= Math.max(minY, node.getY() - 2); y--) {
            for (BlockPos p : BlockPos.iterate(node.getX() - 4, y, node.getZ() - 4,
                    node.getX() + 4, y, node.getZ() + 4)) {
                if (inside(box, p) && !skipped(p) && minable(mc, p) && canHit(mc, box, node, p)) {
                    return p.toImmutable();
                }
            }
        }
        return null;
    }

    private void finishOrWait(MinecraftClient mc, BlockPos[] box) {
        // Some positions are only paused: retry them later.
        if (skipUntil.values().stream().anyMatch(t -> t != FOREVER && t > time)) return;
        if (!cleanup && temporary.stream().anyMatch(p -> inside(box, p) && minable(mc, p))) {
            cleanup = true; // remove our own blocks; no more scaffolding from here on
            return;
        }
        long given = skipUntil.values().stream().filter(t -> t == FOREVER).count();
        AutoUtil.say("Done. Skipped " + given + "; the rest is unbreakable, unsafe or out of 3x3 reach");
        disable();
    }

    private static double flat(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /** Highest remaining block, nearest first, or null. */
    private BlockPos remaining(MinecraftClient mc, BlockPos[] box) {
        for (int y = box[1].getY(); y >= box[0].getY(); y--) {
            BlockPos best = null;
            double bestDistance = Double.MAX_VALUE;
            for (int x = box[0].getX(); x <= box[1].getX(); x++) {
                for (int z = box[0].getZ(); z <= box[1].getZ(); z++) {
                    BlockPos p = new BlockPos(x, y, z);
                    double d = p.getSquaredDistance(mc.player.getBlockPos());
                    if (d >= bestDistance || skipped(p) || !minable(mc, p)) continue;
                    for (Direction side : Direction.values()) {
                        if (value(mc, box, p, side) > 0) {
                            best = p;
                            bestDistance = d;
                            break;
                        }
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    /** Whether standing on node gives a clear shot at p. */
    private boolean canHit(MinecraftClient mc, BlockPos[] box, BlockPos node, BlockPos p) {
        Vec3d eye = new Vec3d(node.getX() + 0.5, node.getY() + mc.player.getStandingEyeHeight(), node.getZ() + 0.5);
        double reach = mc.player.getBlockInteractionRange() - 0.3;
        if (eye.distanceTo(Vec3d.ofCenter(p)) > reach + 0.9) return false;
        for (Direction side : Direction.values()) {
            Vec3d out = eye.subtract(Vec3d.ofCenter(p));
            if (out.x * side.getOffsetX() + out.y * side.getOffsetY() + out.z * side.getOffsetZ() <= 0.5
                    || !passable(mc, p.offset(side)) || value(mc, box, p, side) == 0) continue;
            if (trace(mc, eye, p, side, reach) != null) return true;
        }
        return false;
    }

    private static boolean standable(MinecraftClient mc, BlockPos p) {
        return passable(mc, p) && passable(mc, p.up()) && !passable(mc, p.down()) && !lava(mc, p.down());
    }

    /** Bounded breadth-first search: walk, step up one, drop up to three. Maps node to parent. */
    private Map<BlockPos, BlockPos> explore(MinecraftClient mc, BlockPos[] box, BlockPos start) {
        Map<BlockPos, BlockPos> parents = new LinkedHashMap<>();
        Deque<BlockPos> open = new ArrayDeque<>();
        parents.put(start, null);
        open.add(start);
        while (!open.isEmpty() && parents.size() < MAX_NODES) {
            BlockPos at = open.poll();
            for (Direction d : Direction.Type.HORIZONTAL) {
                BlockPos side = at.offset(d), next = null;
                if (side.getX() < box[0].getX() - 6 || side.getX() > box[1].getX() + 6
                        || side.getZ() < box[0].getZ() - 6 || side.getZ() > box[1].getZ() + 6) continue;
                if (standable(mc, side)) next = side;
                else if (standable(mc, side.up()) && passable(mc, at.up(2))) next = side.up();
                else if (passable(mc, side) && passable(mc, side.up())) {
                    for (int k = 1; k <= 3 && next == null && passable(mc, side.down(k - 1)); k++) {
                        if (standable(mc, side.down(k))) next = side.down(k);
                    }
                }
                if (next != null && !parents.containsKey(next)) {
                    parents.put(next, at);
                    open.add(next);
                }
            }
        }
        return parents;
    }

    private void setPath(Map<BlockPos, BlockPos> parents, BlockPos end, BlockPos newGoal, boolean approach) {
        goal = newGoal;
        approaching = approach;
        path = new ArrayDeque<>();
        for (BlockPos n = end; parents.get(n) != null; n = parents.get(n)) path.addFirst(n);
        if (path.isEmpty()) path.add(end); // already there: step to the centre of the block
        stall = 0;
        closest = Double.MAX_VALUE;
    }

    private void follow(MinecraftClient mc) {
        if (path == null || path.isEmpty()) {
            stopWalking(mc);
            return;
        }
        ClientPlayerEntity p = mc.player;
        BlockPos node = path.peekFirst();
        double dx = node.getX() + 0.5 - p.getX(), dz = node.getZ() + 0.5 - p.getZ();
        double flat = Math.hypot(dx, dz), distance = flat + Math.abs(node.getY() - p.getY());
        if (flat < (path.size() == 1 ? 0.25 : 0.35) && Math.abs(node.getY() - p.getY()) < 0.6) {
            path.pollFirst();
            stall = 0;
            closest = Double.MAX_VALUE;
            return;
        }
        if (distance < closest - 0.1) {
            closest = distance;
            stall = 0;
        } else if (++stall > 30) {
            stopWalking(mc);
            fail(goal); // stuck: blacklist instead of planning the same walk again
            path = null; // re-path on the next tick
            goal = null;
            return;
        }
        if (!passable(mc, node) || lava(mc, node.down())) {
            path = null;
            goal = null; // the world changed: not the goal's fault
            stopWalking(mc);
            return;
        }
        Vec3d aim = new Vec3d(node.getX() + 0.5, p.getEyeY(), node.getZ() + 0.5);
        AutoUtil.turn(p, aim, turnSpeed.get());
        float error = Math.abs(MathHelper.wrapDegrees(AutoUtil.angles(p, aim)[0] - p.getYaw()));
        walking = true;
        mc.options.forwardKey.setPressed(error < 25);
        mc.options.jumpKey.setPressed(p.horizontalCollision || node.getY() > p.getY() + 0.5 && flat < 1.3);
    }

    // ---- placing under the feet ----

    private static boolean scaffoldBlock(ItemStack s) {
        if (!(s.getItem() instanceof BlockItem item) || item.getBlock() instanceof FallingBlock) return false;
        BlockState state = item.getBlock().getDefaultState();
        return state.isOpaqueFullCube() && !state.hasBlockEntity() && !Placement.usable(state);
    }

    private boolean canScaffold(MinecraftClient mc) {
        return scaffold.get() && !cleanup && placed < MAX_SCAFFOLD
                && InventoryUtil.find(mc.player, 36, MineArenaModule::scaffoldBlock) >= 0;
    }

    private boolean place(MinecraftClient mc, BlockPos pos) {
        ClientPlayerEntity player = mc.player;
        if (!mc.world.getBlockState(pos).isReplaceable() || player.getBoundingBox().intersects(new Box(pos))) {
            return false;
        }
        Vec3d eye = player.getEyePos();
        for (Direction d : Direction.values()) {
            BlockPos support = pos.offset(d);
            BlockState base = mc.world.getBlockState(support);
            if (base.isReplaceable() || base.hasBlockEntity() || Placement.usable(base)) continue;
            Direction face = d.getOpposite();
            Vec3d point = Vec3d.ofCenter(support).add(face.getOffsetX() * 0.5, face.getOffsetY() * 0.5,
                    face.getOffsetZ() * 0.5);
            if (eye.distanceTo(point) > player.getBlockInteractionRange()) continue;
            int slot = InventoryUtil.find(player, 36, MineArenaModule::scaffoldBlock);
            if (slot < 0) return false;
            int previous = player.getInventory().getSelectedSlot();
            int hotbar = InventoryUtil.toHotbar(mc, slot, Math.round(Auto.BUILD.restockSlot.get()) - 1,
                    MineArenaModule::scaffoldBlock);
            if (hotbar < 0) return false;
            if (savedSlot < 0) savedSlot = previous;
            player.getInventory().setSelectedSlot(hotbar);
            float[] look = AutoUtil.angles(player, point); // no time to turn smoothly
            player.setYaw(look[0]);
            player.setPitch(look[1]);
            if (!mc.interactionManager.interactBlock(player, Hand.MAIN_HAND,
                    new BlockHitResult(point, face, support, false)).isAccepted()) return false;
            player.swingHand(Hand.MAIN_HAND);
            temporary.add(pos.toImmutable());
            placed++;
            return true;
        }
        return false;
    }

    /** Catches a fall that would hurt: lava, void, or more than four blocks. */
    private void fall(MinecraftClient mc) {
        stopWalking(mc);
        path = null;
        if (!canScaffold(mc) || clutches >= 3) return;
        ClientPlayerEntity p = mc.player;
        BlockPos feet = p.getBlockPos();
        boolean harm = true; // stays true if no floor is found
        for (int i = 1; i <= 32 && feet.getY() - i >= mc.world.getBottomY(); i++) {
            BlockPos q = feet.down(i);
            if (lava(mc, q)) break;
            if (mc.world.getFluidState(q).isIn(FluidTags.WATER)) {
                harm = false;
                break;
            }
            if (!passable(mc, q)) {
                harm = p.fallDistance + i > 4;
                break;
            }
        }
        if (!harm) return;
        for (int down = 1; down <= 3; down++) {
            for (double[] c : new double[][]{{0, 0}, {0.3, 0.3}, {-0.3, 0.3}, {0.3, -0.3}, {-0.3, -0.3}}) {
                if (place(mc, BlockPos.ofFloored(p.getX() + c[0], p.getY() - down, p.getZ() + c[1]))) {
                    clutches++;
                    return;
                }
            }
        }
    }

    private boolean startPillar(MinecraftClient mc) {
        BlockPos base = mc.player.getBlockPos();
        if (!canScaffold(mc) || !mc.player.isOnGround() || !passable(mc, base) || !passable(mc, base.up(2))) {
            return false;
        }
        pillarBase = base;
        pillarTicks = 0;
        return true;
    }

    private void pillar(MinecraftClient mc) {
        stopBreaking(mc);
        mc.options.forwardKey.setPressed(false);
        mc.options.jumpKey.setPressed(true);
        walking = true;
        boolean done = mc.player.getY() >= pillarBase.getY() + 1.0 && place(mc, pillarBase);
        if (done || ++pillarTicks > 30) {
            if (!done) fail(goal != null ? goal : anchor != null ? anchor : pillarBase.up(2));
            pillarBase = null;
            path = null;
            stopWalking(mc);
        }
    }
}