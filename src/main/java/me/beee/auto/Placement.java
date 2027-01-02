package me.beee.auto;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.ComparatorBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FluidFillable;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.RepeaterBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.VerticallyAttachableBlockItem;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;

/** Works out which face to click so the game itself would produce the wanted block. */
record Placement(int slot, BlockHitResult hit, float[] rotation, boolean bucket) {
    Placement(int slot, BlockHitResult hit, float[] rotation) {
        this(slot, hit, rotation, false);
    }

    /** The properties that describe how a player oriented a block. */
    private static final Set<String> ORIENTATION =
            Set.of("facing", "axis", "half", "type", "face", "rotation", "hinge", "orientation",
                    "attachment", "hanging", "vertical_direction");

    static boolean matches(BlockState real, BlockState want) {
        if (real.getBlock() != want.getBlock()) return false;
        for (Property<?> p : want.getProperties()) {
            // A chest's "type" (single/left/right) follows its neighbours, not the click.
            if (p.getName().equals("type") && want.getBlock() instanceof ChestBlock) continue;
            if (ORIENTATION.contains(p.getName()) && !real.get(p).equals(want.get(p))) return false;
        }
        return true;
    }

    private static final double[] OFFSETS = {0.5, 0.2, 0.8};

    private static boolean fluidBlock(BlockState want) {
        return want.getBlock() == Blocks.WATER || want.getBlock() == Blocks.LAVA;
    }

    /** The bucket still needed at this position, or null. Blocks go first, their water second. */
    static Item fluidStep(BlockState real, BlockState want) {
        if (fluidBlock(want)) {
            if (!want.getFluidState().isStill() || !real.isReplaceable() || present(real, want)) return null;
            return want.getBlock() == Blocks.LAVA ? Items.LAVA_BUCKET : Items.WATER_BUCKET;
        }
        return want.contains(Properties.WATERLOGGED) && want.get(Properties.WATERLOGGED)
                && real.contains(Properties.WATERLOGGED) && !real.get(Properties.WATERLOGGED)
                && matches(real, want) ? Items.WATER_BUCKET : null;
    }

    private static Placement bucket(MinecraftClient mc, BlockPos pos, BlockState want, Item item) {
        if (!Auto.BUILD.fluids.get()) return null;
        ClientPlayerEntity player = mc.player;
        boolean lava = item == Items.LAVA_BUCKET;
        // Never pour lava next to yourself.
        if (lava && (!Auto.BUILD.lava.get() || player.getBoundingBox().expand(1.5).intersects(new Box(pos)))) return null;
        int slot = InventoryUtil.find(player, Auto.BUILD.restock.get() ? 36 : 9, s -> s.isOf(item));
        if (slot < 0) return null;
        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();
        BlockState real = mc.world.getBlockState(pos);
        if (!fluidBlock(want)) { // waterlog: look at the block itself
            VoxelShape shape = real.getOutlineShape(mc.world, pos);
            if (shape.isEmpty()) return null;
            BlockHitResult hit = mc.world.raycast(new RaycastContext(eye,
                    shape.getBoundingBox().getCenter().add(pos.getX(), pos.getY(), pos.getZ()),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
            return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)
                    && eye.distanceTo(hit.getPos()) <= reach ? new Placement(slot, hit, null, true) : null;
        }
        for (Direction d : Direction.values()) { // source: look at a neighbour's face
            BlockPos support = pos.offset(d);
            BlockState base = mc.world.getBlockState(support);
            // Water on a fillable block would waterlog that block instead.
            if (base.isReplaceable() || !lava && base.getBlock() instanceof FluidFillable) continue;
            Vec3d point = Vec3d.ofCenter(pos).add(d.getOffsetX() * 0.5, d.getOffsetY() * 0.5, d.getOffsetZ() * 0.5);
            BlockHitResult hit = mc.world.raycast(new RaycastContext(eye,
                    point.add(point.subtract(eye).normalize().multiply(0.1)),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(support)
                    && hit.getSide() == d.getOpposite() && eye.distanceTo(hit.getPos()) <= reach) {
                return new Placement(slot, hit, null, true);
            }
        }
        return null;
    }

    /** A water or lava block that is already in place. */
    static boolean present(BlockState real, BlockState want) {
        return fluidBlock(want) && real.getBlock() == want.getBlock()
                && (real.getFluidState().isStill() || !want.getFluidState().isStill());
    }

    private static boolean doubleSlab(BlockState want) {
        return want.contains(Properties.SLAB_TYPE) && want.get(Properties.SLAB_TYPE) == SlabType.DOUBLE;
    }

    static boolean halfSlab(BlockState real, BlockState want) {
        return doubleSlab(want) && real.getBlock() == want.getBlock()
                && real.get(Properties.SLAB_TYPE) != SlabType.DOUBLE;
    }

    /** Placed, but still needs a second slab or a right click. */
    static boolean unfinished(BlockState real, BlockState want) {
        return halfSlab(real, want) || cost(want) > 0 && matches(real, want) && clickable(real, want);
    }

    private static boolean clickable(BlockState real, BlockState want) {
        Block b = want.getBlock();
        if (b instanceof RepeaterBlock) return differs(real, want, Properties.DELAY);
        if (b instanceof ComparatorBlock) return differs(real, want, Properties.COMPARATOR_MODE);
        if (b instanceof LeverBlock) return differs(real, want, Properties.POWERED);
        if (b instanceof NoteBlock) return differs(real, want, Properties.NOTE);
        if (b instanceof DoorBlock || b instanceof TrapdoorBlock || b instanceof FenceGateBlock) {
            // Iron ones ignore clicks; powered ones are driven by redstone.
            return b != Blocks.IRON_DOOR && b != Blocks.IRON_TRAPDOOR && !want.get(Properties.POWERED)
                    && !real.get(Properties.POWERED) && differs(real, want, Properties.OPEN);
        }
        return false;
    }

    private static <T extends Comparable<T>> boolean differs(BlockState a, BlockState b, Property<T> p) {
        return !a.get(p).equals(b.get(p));
    }

    static Placement plan(MinecraftClient mc, BlockPos pos, BlockState want, boolean exact) {
        BlockState real = mc.world.getBlockState(pos);
        Item fluid = fluidStep(real, want);
        if (fluid != null) {
            Placement pour = bucket(mc, pos, want, fluid);
            if (pour != null || fluidBlock(want)) return pour;
        }
        return real.isReplaceable() ? find(mc, pos, want, exact) : finish(mc, pos, want);
    }

    private static Placement finish(MinecraftClient mc, BlockPos pos, BlockState want) {
        ClientPlayerEntity player = mc.player;
        BlockState real = mc.world.getBlockState(pos);
        if (!unfinished(real, want) || player.isSneaking()) return null;
        Vec3d eye = player.getEyePos();
        int slot = player.getInventory().getSelectedSlot();
        BlockHitResult hit;
        if (halfSlab(real, want)) {
            boolean bottom = real.get(Properties.SLAB_TYPE) == SlabType.BOTTOM;
            Vec3d point = Vec3d.ofCenter(pos);
            slot = InventoryUtil.find(player, Auto.BUILD.restock.get() ? 36 : 9,
                    s -> s.isOf(want.getBlock().asItem()));
            if (slot < 0 || (eye.y > point.y) != bottom || occupied(mc, pos, want)) return null;
            hit = new BlockHitResult(point, bottom ? Direction.UP : Direction.DOWN, pos, false);
        } else {
            VoxelShape shape = real.getOutlineShape(mc.world, pos);
            if (shape.isEmpty()) return null;
            hit = mc.world.raycast(new RaycastContext(eye,
                    shape.getBoundingBox().getCenter().add(pos.getX(), pos.getY(), pos.getZ()),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) return null;
        }
        return eye.distanceTo(hit.getPos()) > player.getBlockInteractionRange() ? null
                : new Placement(slot, hit, null);
    }

    private static boolean occupied(MinecraftClient mc, BlockPos pos, BlockState want) {
        return !want.getCollisionShape(mc.world, pos).isEmpty() && !mc.world.getOtherEntities(null, new Box(pos),
                e -> e instanceof LivingEntity && e.isAlive()).isEmpty();
    }

    /** How many items this schematic position costs; 0 if another position places it. */
    static int cost(BlockState want) {
        if (want.getBlock().asItem() == Items.AIR) return 0;
        if (want.contains(Properties.DOUBLE_BLOCK_HALF)
                && want.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) return 0;
        if (want.contains(Properties.BED_PART) && want.get(Properties.BED_PART) == BedPart.HEAD) return 0;
        return want.contains(Properties.SLAB_TYPE) && want.get(Properties.SLAB_TYPE) == SlabType.DOUBLE ? 2 : 1;
    }

    /**
     * @param exact also require the right orientation
     * @return null if it cannot be placed from where the player stands; slot 9..35 means
     *         the item still has to be moved to the hotbar
     */
    static Placement find(MinecraftClient mc, BlockPos pos, BlockState want, boolean exact) {
        ClientPlayerEntity player = mc.player;
        if (cost(want) == 0 || !mc.world.getBlockState(pos).isReplaceable()) return null;
        if (occupied(mc, pos, want)) return null;
        Item item = want.getBlock().asItem();
        int slot = InventoryUtil.find(player, Auto.BUILD.restock.get() ? 36 : 9, s -> s.isOf(item));
        if (slot < 0) return null;
        ItemStack stack = player.getInventory().getStack(slot);
        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();
        boolean free = exact && Auto.EASY_PLACE.isToggled() && Auto.EASY_PLACE.freeRotation.get()
                && Auto.BUILD.silent() && !Auto.BUILD.spoofRejected();
        Placement spoofed = null; // used only if no natural look gives the right state

        // Plain supports first: usable ones work too, but need sneaking.
        Direction[] order = Direction.values();
        Arrays.sort(order, Comparator.comparing((Direction d) -> interactive(mc, pos.offset(d))));
        for (Direction d : order) {
            BlockPos support = pos.offset(d);
            BlockState base = mc.world.getBlockState(support);
            if (base.isReplaceable()) continue;
            Direction face = d.getOpposite();
            // Torches and signs: the wall variant needs a side face, the standing one does not.
            if (stack.getItem() instanceof VerticallyAttachableBlockItem attach
                    && (attach.getBlock() != want.getBlock()) == face.getAxis().isVertical()) continue;
            Vec3d center = Vec3d.ofCenter(pos).add(d.getOffsetX() * 0.5, d.getOffsetY() * 0.5, d.getOffsetZ() * 0.5);
            for (double u : OFFSETS) {
                for (double v : OFFSETS) {
                    Vec3d point = switch (face.getAxis()) {
                        case X -> center.add(0, u - 0.5, v - 0.5);
                        case Y -> center.add(u - 0.5, 0, v - 0.5);
                        case Z -> center.add(v - 0.5, u - 0.5, 0);
                    };
                    Vec3d out = eye.subtract(point);
                    if (eye.distanceTo(point) > reach || out.x * face.getOffsetX() + out.y * face.getOffsetY()
                            + out.z * face.getOffsetZ() <= 0) continue;

                    BlockHitResult hit = new BlockHitResult(point, face, support, false);
                    // Ask the block what it would become if the player looked at this point.
                    float[] look = AutoUtil.angles(player, point);
                    BlockState result = predict(player, stack, hit, pos, want, look[0], look[1]);
                    if (result == null) continue;
                    // A double slab starts as either half; finish() adds the other one.
                    boolean natural = !exact || matches(result, want)
                            || doubleSlab(want) && result.getBlock() == want.getBlock();
                    // Spoofed looks are costly: only try the centre lines.
                    if (!natural && (!free || spoofed != null || u != 0.5 && v != 0.5)) continue;

                    BlockHitResult sight = mc.world.raycast(new RaycastContext(eye, point,
                            RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
                    if (sight.getType() != HitResult.Type.MISS && !sight.getBlockPos().equals(support)) continue;
                    if (natural) return new Placement(slot, hit, null);
                    float[] turned = rotationFor(player, stack, hit, pos, want);
                    if (turned != null) spoofed = new Placement(slot, hit, turned);
                }
            }
        }
        return spoofed;
    }

    /** Whether clicking with this rotation still gives the wanted block. */
    static boolean yields(MinecraftClient mc, BlockPos pos, BlockState want, Placement plan, float yaw, float pitch) {
        ItemStack stack = mc.player.getInventory().getStack(plan.slot());
        BlockState result = predict(mc.player, stack, plan.hit(), pos, want, yaw, pitch);
        return result != null && (matches(result, want)
                || doubleSlab(want) && result.getBlock() == want.getBlock());
    }

    /** The state vanilla would place with this look, or null. Restores the view. */
    private static BlockState predict(ClientPlayerEntity player, ItemStack stack, BlockHitResult hit, BlockPos pos,
            BlockState want, float yaw, float pitch) {
        float oldYaw = player.getYaw(), oldPitch = player.getPitch();
        player.setYaw(yaw);
        player.setPitch(pitch);
        ItemPlacementContext context = new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit);
        BlockState result = context.canPlace() && context.getBlockPos().equals(pos)
                ? want.getBlock().getPlacementState(context) : null;
        player.setYaw(oldYaw);
        player.setPitch(oldPitch);
        return result;
    }

    /** A {yaw, pitch} that produces the wanted orientation on this hit, or null. */
    private static float[] rotationFor(ClientPlayerEntity player, ItemStack stack, BlockHitResult hit, BlockPos pos,
            BlockState want) {
        for (float pitch : new float[]{0, 89, -89}) {
            for (int i = 0; i < 16; i++) { // 16 steps also covers signs and heads
                float yaw = i * 22.5f - 180;
                BlockState result = predict(player, stack, hit, pos, want, yaw, pitch);
                if (result != null && matches(result, want)) return new float[]{yaw, pitch};
            }
        }
        return null;
    }

    /** Right clicking this opens or toggles it instead of placing, unless sneaking. */
    static boolean interactive(MinecraftClient mc, BlockPos p) {
        return mc.world.getBlockEntity(p) != null || usable(mc.world.getBlockState(p));
    }

    static boolean usable(BlockState state) {
        String key = state.getBlock().getTranslationKey();
        return key.endsWith("_door") || key.endsWith("trapdoor") || key.endsWith("_button") || key.endsWith("lever")
                || key.endsWith("fence_gate") || key.endsWith("crafting_table") || key.endsWith("anvil")
                || key.endsWith("_bed") || key.endsWith("note_block") || key.endsWith("repeater")
                || key.endsWith("comparator") || key.endsWith("stonecutter") || key.endsWith(".loom")
                || key.endsWith("cartography_table") || key.endsWith("smithing_table") || key.endsWith("grindstone");
    }
}
