package me.beee.auto;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.screen.CrafterScreenHandler;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Opens crafters and locks the grid slots to match a schematic, a preset or a custom pattern. */
public final class AutoCrafterModule extends Module {
    /** Disabled slots per recipe; slots are 0..8, left to right, top to bottom. */
    private static final Map<String, int[]> PRESETS = Map.of(
            "Furnace / Chest", new int[]{4},
            "Hopper", new int[]{1, 6, 8},
            "Full 3x3", new int[]{},
            "2x2", new int[]{2, 5, 6, 7, 8},
            "Row of 3", new int[]{3, 4, 5, 6, 7, 8},
            "Sticks", new int[]{1, 2, 4, 5, 6, 7, 8});

    public final ChoiceSetting source = (ChoiceSetting) add(new ChoiceSetting("Source", "", "Schematic",
            () -> List.of("Schematic", "Preset", "Custom")));
    public final ChoiceSetting recipe = (ChoiceSetting) add(new ChoiceSetting("Recipe", "For Preset", "Furnace / Chest",
            () -> List.of("Furnace / Chest", "Hopper", "Full 3x3", "2x2", "Row of 3", "Sticks")));
    public final Setting<Boolean> autoOpen = add(new Setting<>("Auto open", "Crafters in reach", true));
    public final SliderSetting delay = (SliderSetting) add(new SliderSetting("Click delay", "Ticks", 4, 2, 20, 1));
    private final List<Setting<Boolean>> custom = new java.util.ArrayList<>();

    private final Map<BlockPos, Long> skip = new HashMap<>();
    private BlockPos pos, looked;
    private boolean opened, aimed, blocked;
    private int timer, handled = -1;
    private long time;
    private String config = "";

    public AutoCrafterModule() {
        super("Auto Crafter Fill", "Sets crafter slot locks", Category.AUTOMATIC);
        for (int i = 1; i <= 9; i++) custom.add(add(new Setting<>("Lock slot " + i, "For Custom", false)));
    }

    /** True slots are locked; null means leave this crafter alone. */
    private boolean[] mask(BlockPos at) {
        boolean[] out = new boolean[9];
        if (source.get().equals("Custom")) {
            for (int i = 0; i < 9; i++) out[i] = custom.get(i).get();
            return out;
        }
        int[] slots = source.get().equals("Preset") ? PRESETS.get(recipe.get()) : Auto.SCHEMATIC.crafterSlots(at);
        if (slots == null) return null;
        for (int s : slots) if (s >= 0 && s < 9) out[s] = true;
        return out;
    }

    private void reset() {
        pos = null;
        opened = aimed = blocked = false;
        timer = 0;
    }

    /** @return true while busy, so Auto Building waits. */
    boolean tick(MinecraftClient mc) {
        time++;
        if (!isToggled() || mc.player == null || mc.world == null) {
            reset();
            skip.clear();
            handled = -1;
            return false;
        }
        String now = source.get() + recipe.get() + custom.stream().map(c -> c.get() ? "1" : "0").reduce("", String::concat)
                + Auto.SCHEMATIC.file.get();
        if (!now.equals(config)) {
            config = now;
            skip.clear();
        }

        if (mc.player.currentScreenHandler instanceof CrafterScreenHandler handler) {
            if (handler.syncId == handled) return true; // done: manual changes stay
            if (pos == null) pos = looked;
            if (pos == null) return true;
            if (++timer < Math.round(delay.get())) return true; // also lets the contents sync
            timer = 0;
            boolean[] want = mask(pos);
            for (int i = 0; want != null && i < 9; i++) {
                if (handler.isSlotDisabled(i) == want[i]) continue;
                if (want[i] && handler.getSlot(i).hasStack()) { // vanilla cannot lock a filled slot
                    blocked = true;
                    continue;
                }
                handler.setSlotEnabled(i, !want[i]);
                mc.interactionManager.slotChangedState(i, handler.syncId, !want[i]);
                return true;
            }
            if (blocked) AutoUtil.say("Crafter has items in a slot that should be locked");
            handled = handler.syncId;
            skip.put(pos, blocked ? time + 200 : Long.MAX_VALUE);
            if (opened) mc.player.closeHandledScreen();
            reset();
            return true;
        }

        if (mc.currentScreen != null) return false;
        if (opened) { // waiting for the server to open it
            if (++timer > 40) {
                skip.put(pos, time + 200);
                reset();
            }
            return true;
        }
        looked = mc.crosshairTarget instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK
                && mc.world.getBlockState(b.getBlockPos()).isOf(Blocks.CRAFTER) ? b.getBlockPos() : null;
        if (!autoOpen.get() || mc.player.isSneaking() || !AutoUtil.ready(mc)) return false;

        Vec3d eye = mc.player.getEyePos();
        double reach = mc.player.getBlockInteractionRange();
        for (BlockPos p : BlockPos.iterateOutwards(BlockPos.ofFloored(eye), 5, 5, 5)) {
            if (!mc.world.getBlockState(p).isOf(Blocks.CRAFTER) || skip.getOrDefault(p, 0L) > time
                    || mask(p) == null) continue;
            BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, Vec3d.ofCenter(p),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(p)
                    || eye.distanceTo(hit.getPos()) > reach) continue;
            boolean onTarget = AutoUtil.turn(mc.player, hit.getPos(), Auto.BUILD.turnSpeed.get());
            if (!onTarget || !aimed) {
                aimed = onTarget;
                return true;
            }
            pos = p.toImmutable();
            opened = true;
            timer = 0;
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
            return true;
        }
        aimed = false;
        return false;
    }
}
