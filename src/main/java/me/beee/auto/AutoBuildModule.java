package me.beee.auto;

import me.beee.api.Category;
import me.beee.api.ColorSetting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

/** Places missing schematic blocks within reach. It never moves you. */
public final class AutoBuildModule extends Module {
    public final ColorSetting circle = (ColorSetting) add(new ColorSetting("Circle color", 180));
    public final SliderSetting delay = (SliderSetting) add(new SliderSetting("Place delay", "Ticks", 4, 0, 20, 1));
    public final SliderSetting turnSpeed = (SliderSetting) add(new SliderSetting("Turn speed", "Degrees per second", 360, 90, 1440, 30));

    private BlockPos target, requested;
    private boolean aimed;
    private int wait;

    public AutoBuildModule() {
        super("Auto Building", "Builds the schematic around you", Category.AUTOMATIC);
    }

    @Override
    public boolean persistent() {
        return false;
    }

    @Override
    public void onEnable() {
        if (!Auto.SCHEMATIC.isToggled()) Auto.SCHEMATIC.enable();
    }

    @Override
    public void onDisable() {
        target = null;
    }

    /** Easy Place asks for one block this way, even while Auto Building is off. */
    void request(BlockPos pos) {
        requested = pos;
    }

    public void tick(MinecraftClient mc) {
        if (wait > 0) {
            wait--;
            return;
        }
        if (!(isToggled() || requested != null) || !AutoUtil.ready(mc)) return;
        boolean exact = Auto.EASY_PLACE.isToggled();
        Placement plan = null;
        if (requested != null) target = requested;
        if (target != null) plan = plan(mc, target, exact);
        if (plan == null) {
            requested = null;
            target = null;
            aimed = false;
            if (!isToggled()) return;
            // Lowest first so upper blocks have support; the list is already nearest first.
            for (BlockPos p : Auto.SCHEMATIC.missing().stream()
                    .sorted((a, b) -> Integer.compare(a.getY(), b.getY())).toList()) {
                plan = plan(mc, p, exact);
                if (plan != null) {
                    target = p;
                    break;
                }
            }
        }
        if (plan == null) return;

        // Click only after a full tick of looking there, so the server already knows the rotation.
        boolean onTarget = AutoUtil.turn(mc.player, plan.hit().getPos(), turnSpeed.get());
        if (!onTarget || !aimed) {
            aimed = onTarget;
            return;
        }
        mc.player.getInventory().setSelectedSlot(plan.slot());
        if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, plan.hit()).isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
        }
        target = null;
        requested = null;
        aimed = false;
        wait = Math.round(delay.get());
    }

    private static Placement plan(MinecraftClient mc, BlockPos p, boolean exact) {
        BlockState want = Auto.SCHEMATIC.wanted(p);
        return want == null ? null : Placement.find(mc, p, want, exact);
    }
}
