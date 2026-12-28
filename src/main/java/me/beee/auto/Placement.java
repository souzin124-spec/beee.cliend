package me.beee.auto;

import java.util.Set;
import net.minecraft.block.BlockState;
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
import net.minecraft.world.RaycastContext;

/** Works out which face to click so the game itself would produce the wanted block. */
record Placement(int slot, BlockHitResult hit, float[] rotation) {
    /** The properties that describe how a player oriented a block. */
    private static final Set<String> ORIENTATION =
            Set.of("facing", "axis", "half", "type", "face", "rotation", "hinge", "orientation");

    static boolean matches(BlockState real, BlockState want) {
        if (real.getBlock() != want.getBlock()) return false;
        for (Property<?> p : want.getProperties()) {
            if (ORIENTATION.contains(p.getName()) && !real.get(p).equals(want.get(p))) return false;
        }
        return true;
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
        if (!want.getCollisionShape(mc.world, pos).isEmpty() && !mc.world.getOtherEntities(null, new Box(pos),
                e -> e instanceof LivingEntity && e.isAlive()).isEmpty()) return null;
        Item item = want.getBlock().asItem();
        int slot = InventoryUtil.find(player, Auto.BUILD.restock.get() ? 36 : 9, s -> s.isOf(item));
        if (slot < 0) return null;
        ItemStack stack = player.getInventory().getStack(slot);
        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();
        boolean free = exact && Auto.EASY_PLACE.isToggled() && Auto.EASY_PLACE.freeRotation.get();
        Placement spoofed = null; // used only if no natural look gives the right state

        for (Direction d : Direction.values()) {
            BlockPos support = pos.offset(d);
            BlockState base = mc.world.getBlockState(support);
            // Skip supports that would open or toggle instead of accepting a block.
            if (base.isReplaceable() || mc.world.getBlockEntity(support) != null || usable(base)) continue;
            Direction face = d.getOpposite();
            // Torches and signs: the wall variant needs a side face, the standing one does not.
            if (stack.getItem() instanceof VerticallyAttachableBlockItem attach
                    && (attach.getBlock() != want.getBlock()) == face.getAxis().isVertical()) continue;
            double[] heights = face.getOffsetY() == 0 ? new double[]{0.5, 0.25, 0.75} : new double[]{0};
            for (double height : heights) {
                Vec3d point = new Vec3d(support.getX() + 0.5 + face.getOffsetX() * 0.5,
                        face.getOffsetY() == 0 ? support.getY() + height
                                : support.getY() + 0.5 + face.getOffsetY() * 0.5,
                        support.getZ() + 0.5 + face.getOffsetZ() * 0.5);
                Vec3d out = eye.subtract(point);
                if (eye.distanceTo(point) > reach
                        || out.x * face.getOffsetX() + out.y * face.getOffsetY() + out.z * face.getOffsetZ() <= 0) continue;
                BlockHitResult sight = mc.world.raycast(new RaycastContext(eye, point,
                        RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
                if (sight.getType() != HitResult.Type.MISS && !sight.getBlockPos().equals(support)) continue;

                BlockHitResult hit = new BlockHitResult(point, face, support, false);
                // Ask the block what it would become if the player looked at this point.
                float[] look = AutoUtil.angles(player, point);
                BlockState result = predict(player, stack, hit, pos, want, look[0], look[1]);
                if (result == null) continue;
                if (!exact || matches(result, want)) return new Placement(slot, hit, null);
                if (!free || spoofed != null) continue;
                float[] turned = rotationFor(player, stack, hit, pos, want);
                if (turned != null) spoofed = new Placement(slot, hit, turned);
            }
        }
        return spoofed;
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

    static boolean usable(BlockState state) {
        String key = state.getBlock().getTranslationKey();
        return key.endsWith("_door") || key.endsWith("trapdoor") || key.endsWith("_button") || key.endsWith("lever")
                || key.endsWith("fence_gate") || key.endsWith("crafting_table") || key.endsWith("anvil")
                || key.endsWith("_bed") || key.endsWith("note_block") || key.endsWith("repeater")
                || key.endsWith("comparator");
    }
}