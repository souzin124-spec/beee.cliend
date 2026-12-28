package me.beee.auto;

import java.util.HashMap;
import java.util.Map;
import me.beee.api.Category;
import me.beee.api.ColorSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

/** Places missing schematic blocks within reach. It never moves you. */
public final class AutoBuildModule extends Module {
    public final ColorSetting circle = (ColorSetting) add(new ColorSetting("Circle color", 180));
    public final SliderSetting delay = (SliderSetting) add(new SliderSetting("Place delay", "Ticks", 4, 0, 20, 1));
    public final SliderSetting turnSpeed = (SliderSetting) add(new SliderSetting("Turn speed", "Degrees per second", 360, 90, 1440, 30));
    public final Setting<Boolean> restock = add(new Setting<>("Restock from inventory", "", true));
    public final SliderSetting restockSlot = (SliderSetting) add(new SliderSetting("Restock slot", "If hotbar is full", 9, 1, 9, 1));

    private BlockPos target, requested;
    private boolean aimed, sneaking;
    private int wait;
    private long time, lastWarning;
    private final Map<BlockPos, Integer> attempts = new HashMap<>();
    private final Map<BlockPos, Long> cooldown = new HashMap<>();

    public AutoBuildModule() {
        super("Auto Building", "Builds the schematic around you", Category.AUTOMATIC);
    }

    @Override
    public boolean persistent() {
        return false;
    }

    @Override
    public void onEnable() {
        attempts.clear();
        cooldown.clear();
        if (!Auto.SCHEMATIC.isToggled()) Auto.SCHEMATIC.enable();
    }

    @Override
    public void onDisable() {
        target = null;
        aimed = sneaking = false;
    }

    /** Read by KeyboardInputMixin: hold sneak while placing against a usable block. */
    public boolean sneaking() {
        return sneaking && !Auto.MINE.isToggled();
    }

    /** Easy Place asks for one block this way, even while Auto Building is off. */
    void request(BlockPos pos) {
        requested = pos;
    }

    public void tick(MinecraftClient mc) {
        time++;
        if (wait > 0) {
            wait--;
            return;
        }
        if (!(isToggled() || requested != null) || !AutoUtil.ready(mc)) {
            sneaking = false;
            return;
        }
        Placement plan = null;
        if (requested != null) target = requested;
        if (target != null) plan = plan(mc, target);
        if (plan == null) {
            // Out of sight from the lower sneaking eye: do not retry it at once.
            if (sneaking && target != null) cooldown.put(target, time + 100);
            requested = null;
            target = null;
            aimed = sneaking = false;
            if (!isToggled()) return;
            // Lowest first so upper blocks have support; the list is already nearest first.
            for (BlockPos p : Auto.SCHEMATIC.missing().stream()
                    .sorted((a, b) -> Integer.compare(a.getY(), b.getY())).toList()) {
                if (cooldown.getOrDefault(p, 0L) > time) continue;
                plan = plan(mc, p);
                if (plan != null) {
                    target = p;
                    break;
                }
            }
        }
        if (plan == null) {
            warnShortage(mc);
            wait = 5; // nothing to do: do not rescan every tick
            return;
        }

        if (plan.slot() >= 9) {
            int moved = InventoryUtil.toHotbar(mc, plan.slot(), Math.round(restockSlot.get()) - 1, this::needed);
            aimed = sneaking = false;
            wait = moved < 0 ? 10 : Math.max(3, Math.round(delay.get())); // let the server sync
            return;
        }

        // Sneak first, so the server has it before the click arrives.
        sneaking |= !plan.hit().getBlockPos().equals(target) && Placement.interactive(mc, plan.hit().getBlockPos());
        if (sneaking && !mc.player.isSneaking()) {
            aimed = false;
            return;
        }

        // Click only after a full tick of looking there, so the server already knows the rotation.
        boolean onTarget = AutoUtil.turn(mc.player, plan.hit().getPos(), turnSpeed.get());
        if (!onTarget || !aimed) {
            aimed = onTarget;
            return;
        }
        mc.player.getInventory().setSelectedSlot(plan.slot());
        float yaw = mc.player.getYaw(), pitch = mc.player.getPitch();
        // Send the shortest turn: a wrapped yaw would look like a huge snap.
        if (plan.rotation() != null) {
            look(mc, yaw + MathHelper.wrapDegrees(plan.rotation()[0] - yaw), plan.rotation()[1]);
        }
        // Slabs and click-to-adjust blocks need several clicks (note blocks up to 24).
        int limit = mc.world.getBlockState(target).isReplaceable() ? 3 : 30;
        if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, plan.hit()).isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
        }
        if (plan.rotation() != null) look(mc, yaw, pitch); // the client would not resend it by itself
        // A position that keeps failing (server refuses) is left alone for a while.
        if (attempts.merge(target, 1, Integer::sum) >= limit) {
            attempts.remove(target);
            cooldown.put(target, time + 100);
        }
        target = null;
        requested = null;
        aimed = sneaking = false;
        wait = Math.round(delay.get());
    }

    private static void look(MinecraftClient mc, float yaw, float pitch) {
        mc.player.setYaw(yaw);
        mc.player.setPitch(pitch);
        mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                yaw, pitch, mc.player.isOnGround(), mc.player.horizontalCollision));
    }

    private boolean needed(ItemStack stack) {
        return Auto.SCHEMATIC.materials().stream().anyMatch(m -> stack.isOf(m.item()));
    }

    private void warnShortage(MinecraftClient mc) {
        if (time - lastWarning < 100) return;
        for (BlockPos p : Auto.SCHEMATIC.missing()) {
            BlockState want = Auto.SCHEMATIC.wanted(p);
            if (want == null || Placement.cost(want) == 0) continue;
            Item item = want.getBlock().asItem();
            if (InventoryUtil.count(mc.player, item) == 0) {
                AutoUtil.say("Missing item: " + new ItemStack(item).getName().getString());
                lastWarning = time;
                return;
            }
        }
    }

    /** Always exact: a wrong orientation is worse than a gap. */
    private static Placement plan(MinecraftClient mc, BlockPos p) {
        BlockState want = Auto.SCHEMATIC.wanted(p);
        return want == null ? null : Placement.plan(mc, p, want, true);
    }
}