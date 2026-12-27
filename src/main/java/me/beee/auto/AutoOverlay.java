package me.beee.auto;

import me.beee.player.Projector;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Selection box, schematic outlines and the reach circle. */
public final class AutoOverlay {
    private AutoOverlay() {
    }

    public static void render(DrawContext c, float tickProgress) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || mc.options.hudHidden) return;
        boolean arena = Auto.ARENA.isToggled(), schematic = Auto.SCHEMATIC.isToggled(), build = Auto.BUILD.isToggled();
        if (!(arena || schematic || build)) return;
        Projector view = new Projector(mc, tickProgress);

        BlockPos[] box = Auto.ARENA.box();
        if (arena && box != null) {
            view.box(c, box[0].getX(), box[0].getY(), box[0].getZ(),
                    box[1].getX() + 1, box[1].getY() + 1, box[1].getZ() + 1, 0xFFFFFFFF);
        }
        if (schematic) {
            for (BlockPos p : Auto.SCHEMATIC.missing()) outline(c, view, p, 0.1, 0xA055FFFF);
            if (Auto.ARENA.mistakes.get()) {
                for (BlockPos p : Auto.SCHEMATIC.wrong()) outline(c, view, p, 0, 0xFFAA33FF);
            }
        }
        if (build) {
            Vec3d feet = mc.player.getLerpedPos(tickProgress);
            double reach = mc.player.getBlockInteractionRange(), eye = mc.player.getStandingEyeHeight();
            double radius = Math.sqrt(Math.max(0, reach * reach - eye * eye)); // reach at floor level
            int color = Auto.BUILD.circle.argb();
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI / 24, b = (i + 1) * Math.PI / 24;
                view.line(c, feet.x + Math.cos(a) * radius, feet.y + 0.05, feet.z + Math.sin(a) * radius,
                        feet.x + Math.cos(b) * radius, feet.y + 0.05, feet.z + Math.sin(b) * radius, color);
            }
        }
    }

    private static void outline(DrawContext c, Projector view, BlockPos p, double inset, int color) {
        view.box(c, p.getX() + inset, p.getY() + inset, p.getZ() + inset,
                p.getX() + 1 - inset, p.getY() + 1 - inset, p.getZ() + 1 - inset, color);
    }
}
