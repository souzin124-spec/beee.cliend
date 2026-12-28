package me.beee.auto;

import me.beee.gui.BeeeDraw;
import me.beee.player.Projector;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Selection box, schematic outlines, material list and the reach circle. */
public final class AutoOverlay {
    private static final int ROWS = 10;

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
            frame(c, view, box, Auto.ARENA.frame.argb(), "Selection");
        }
        if (schematic) {
            BlockPos[] bounds = Auto.SCHEMATIC.bounds();
            if (bounds != null) frame(c, view, bounds, Auto.SCHEMATIC.frame.argb(), "Schematic");
            for (BlockPos p : Auto.SCHEMATIC.missing()) outline(c, view, p, 0.1, 0xA055FFFF);
            if (Auto.SCHEMATIC.ghost.get()) icons(c, mc, view);
            if (Auto.ARENA.mistakes.get()) {
                for (BlockPos p : Auto.SCHEMATIC.wrong()) outline(c, view, p, 0, 0xFFAA33FF);
            }
            if (Auto.SCHEMATIC.materialList.get()) materials(c);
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

    /** Item icons for blocks that have no block model to ghost. */
    private static void icons(DrawContext c, MinecraftClient mc, Projector view) {
        for (var e : Auto.SCHEMATIC.ghosts().entrySet()) {
            if (GhostRenderer.hasModel(mc, e.getValue())) continue;
            BlockPos p = e.getKey();
            float[] at = view.project(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
            if (at != null) {
                c.drawItem(new ItemStack(e.getValue().getBlock().asItem()), Math.round(at[0]) - 8,
                        Math.round(at[1]) - 8);
            }
        }
    }

    private static void materials(DrawContext c) {
        var list = Auto.SCHEMATIC.materials();
        int right = c.getScaledWindowWidth() - 4;
        int y = 60;
        for (int i = 0; i < Math.min(ROWS, list.size()); i++, y += 18) {
            var m = list.get(i);
            ItemStack stack = new ItemStack(m.item());
            c.drawItem(stack, right - 16, y);
            BeeeDraw.textR(c, stack.getName().getString() + "  " + m.have() + "/" + m.need(), right - 20, y + 4,
                    m.have() >= m.need() ? 0xFF55FF55 : m.have() > 0 ? 0xFFFFFF55 : 0xFFFF5555);
        }
        if (list.size() > ROWS) BeeeDraw.textR(c, "+" + (list.size() - ROWS) + " more", right - 20, y, 0xFFAAAAAA);
    }

    /** A box around the whole area with its size written above it. */
    private static void frame(DrawContext c, Projector view, BlockPos[] b, int color, String name) {
        view.box(c, b[0].getX(), b[0].getY(), b[0].getZ(), b[1].getX() + 1, b[1].getY() + 1, b[1].getZ() + 1, color);
        float[] at = view.project((b[0].getX() + b[1].getX() + 1) / 2.0, b[1].getY() + 1.4,
                (b[0].getZ() + b[1].getZ() + 1) / 2.0);
        if (at == null) return;
        BeeeDraw.textC(c, name + " " + (b[1].getX() - b[0].getX() + 1) + " x " + (b[1].getY() - b[0].getY() + 1)
                + " x " + (b[1].getZ() - b[0].getZ() + 1), Math.round(at[0]), Math.round(at[1]), color);
    }

    private static void outline(DrawContext c, Projector view, BlockPos p, double inset, int color) {
        view.box(c, p.getX() + inset, p.getY() + inset, p.getZ() + inset,
                p.getX() + 1 - inset, p.getY() + 1 - inset, p.getZ() + 1 - inset, color);
    }
}