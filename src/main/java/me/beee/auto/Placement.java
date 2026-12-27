package me.beee.auto;

import java.util.Set;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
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
record Placement(int slot, BlockHitResult hit) {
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

    /**
     * @param exact also require the right orientation
     * @return null if it cannot be placed from where the player stands
     */
    static Placement find(MinecraftClient mc, BlockPos pos, BlockState want, boolean exact) {
        ClientPlayerEntity player = mc.player;
        if (!mc.world.getBlockState(pos).isReplaceable()) return null;
        if (!want.getCollisionShape(mc.world, pos).isEmpty() && !mc.world.getOtherEntities(null, new Box(pos),
                e -> e instanceof LivingEntity && e.isAlive()).isEmpty()) return null;
        int slot = -1;
        for (int i = 0; i < 9 && slot < 0; i++) {
            if (player.getInventory().getStack(i).getItem() instanceof BlockItem item
                    && item.getBlock() == want.getBlock()) slot = i;
        }
        if (slot < 0) return null;
        ItemStack stack = player.getInventory().getStack(slot);
        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();

        for (Direction d : Direction.values()) {
            BlockPos support = pos.offset(d);
            BlockState base = mc.world.getBlockState(support);
            // Skip supports that would open or toggle instead of accepting a block.
            if (base.isReplaceable() || mc.world.getBlockEntity(support) != null || usable(base)) continue;
            Direction face = d.getOpposite();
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
                float yaw = player.getYaw(), pitch = player.getPitch();
                float[] look = AutoUtil.angles(player, point);
                player.setYaw(look[0]);
                player.setPitch(look[1]);
                ItemPlacementContext context = new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit);
                BlockState result = context.canPlace() && context.getBlockPos().equals(pos)
                        ? want.getBlock().getPlacementState(context) : null;
                player.setYaw(yaw);
                player.setPitch(pitch);
                if (result != null && (!exact || matches(result, want))) return new Placement(slot, hit);
            }
        }
        return null;
    }

    private static boolean usable(BlockState state) {
        String key = state.getBlock().getTranslationKey();
        return key.endsWith("_door") || key.endsWith("trapdoor") || key.endsWith("_button") || key.endsWith("lever")
                || key.endsWith("fence_gate") || key.endsWith("crafting_table") || key.endsWith("anvil")
                || key.endsWith("_bed") || key.endsWith("note_block") || key.endsWith("repeater")
                || key.endsWith("comparator");
    }
}
