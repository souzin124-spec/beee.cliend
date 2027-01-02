package me.beee.auto;

import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.module.Module;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * On its own: use an outline and the right block is chosen and oriented.
 * With Auto Building: makes it require the schematic's orientation.
 */
public final class EasyPlaceModule extends Module {
    /** Off: orientation depends on where you stand. Needs Auto Building's Silent rotation mode. */
    public final Setting<Boolean> freeRotation = add(new Setting<>("Force Schematic Orientation", "", true));

    public EasyPlaceModule() {
        super("Easy Place", "Right block and orientation from the schematic", Category.AUTOMATIC);
    }

    /** Called when you press use. True if the press was taken over. */
    public boolean use(MinecraftClient mc) {
        if (!isToggled() || !AutoUtil.ready(mc)) return false;
        Vec3d eye = mc.player.getEyePos(), look = mc.player.getRotationVector();
        BlockPos last = null;
        for (double t = 0; t <= mc.player.getBlockInteractionRange(); t += 0.1) {
            BlockPos p = BlockPos.ofFloored(eye.add(look.multiply(t)));
            if (p.equals(last)) continue;
            last = p;
            BlockState real = mc.world.getBlockState(p), want = Auto.SCHEMATIC.wanted(p);
            boolean half = want != null && Placement.halfSlab(real, want);
            if (!real.isReplaceable() && !half) return false; // a real block is in the way
            if (want != null && Placement.plan(mc, p, want, true) != null) {
                Auto.BUILD.request(p);
                return true;
            }
        }
        return false;
    }
}

