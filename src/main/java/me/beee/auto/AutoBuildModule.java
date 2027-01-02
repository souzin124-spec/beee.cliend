package me.beee.auto;

import java.util.HashMap;
import java.util.Map;
import me.beee.api.Category;
import me.beee.api.ChoiceSetting;
import me.beee.api.ColorSetting;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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

    public final ChoiceSetting rotationMode = (ChoiceSetting) add(new ChoiceSetting("Rotation mode",
            "Silent keeps your view; Strict turns it", "Silent", () -> List.of("Silent", "Strict")));
    public final SliderSetting hold = (SliderSetting) add(new SliderSetting("Rotation hold", "Ticks before click (Silent)", 2, 2, 6, 1));
    public final SliderSetting jitter = (SliderSetting) add(new SliderSetting("Delay jitter", "Extra random ticks", 0, 0, 5, 1));
    public final Setting<Boolean> debug = add(new Setting<>("Debug placement log", "", false));

    public final Setting<Boolean> fluids = add(new Setting<>("Place water and lava", "From buckets", true));
    public final Setting<Boolean> lava = add(new Setting<>("Allow lava", "", true));

    private static final Logger LOG = LoggerFactory.getLogger("beee/place");
    private record Check(BlockState want, long due, boolean silent, boolean bucket) {}
    private final Map<BlockPos, Check> checks = new HashMap<>();
    private float[] spoof;
    private BlockPos spoofPos;
    private int held, failures;
    private boolean spoofRejected;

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
        checks.clear();
        failures = 0;
        spoofRejected = false;
        if (!Auto.SCHEMATIC.isToggled()) Auto.SCHEMATIC.enable();
    }

    @Override
    public void onDisable() {
        target = requested = null;
        aimed = sneaking = false;
        spoof = null;
    }

    boolean silent() {
        return rotationMode.get().equals("Silent");
    }

    boolean spoofRejected() {
        return spoofRejected;
    }

    /** {yaw, pitch} that ClientPlayerEntityMixin reports to the server, or null. */
    public float[] serverRotation() {
        return Auto.MINE.isToggled() ? null : spoof;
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
        verify(mc);
        if (wait > 0) {
            wait--;
            return;
        }
        if (!(isToggled() || requested != null) || !AutoUtil.ready(mc)) {
            sneaking = false;
            spoof = null;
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
            // Fluids last, so they do not flow into spots that still need a block.
            java.util.function.Predicate<BlockPos> pour = p -> {
                BlockState w = Auto.SCHEMATIC.wanted(p);
                return w != null && Placement.fluidStep(mc.world.getBlockState(p), w) != null;
            };
            for (BlockPos p : Auto.SCHEMATIC.missing().stream()
                    .sorted(java.util.Comparator.comparing((BlockPos p) -> pour.test(p))
                            .thenComparingInt(BlockPos::getY)).toList()) {
                if (cooldown.getOrDefault(p, 0L) > time) continue;
                plan = plan(mc, p);
                if (plan != null) {
                    target = p;
                    break;
                }
            }
        }
        if (plan == null) {
            spoof = null;
            warnShortage(mc);
            wait = 5; // nothing to do: do not rescan every tick
            return;
        }

        if (plan.slot() >= 9) {
            int moved = InventoryUtil.toHotbar(mc, plan.slot(), Math.round(restockSlot.get()) - 1, this::needed);
            aimed = sneaking = false;
            spoof = null;
            wait = moved < 0 ? 10 : Math.max(3, Math.round(delay.get())); // let the server sync
            return;
        }

        // Sneak first, so the server has it before the click arrives.
        sneaking |= !plan.bucket() && !plan.hit().getBlockPos().equals(target) && Placement.interactive(mc, plan.hit().getBlockPos());
        if (sneaking && !mc.player.isSneaking()) {
            aimed = false;
            return;
        }

        BlockState want = Auto.SCHEMATIC.wanted(target);
        if (want == null) {
            target = requested = null;
            spoof = null;
            return;
        }
        BlockState before = mc.world.getBlockState(target);
        float yaw = mc.player.getYaw(), pitch = mc.player.getPitch();
        float[] send = null;
        if (silent()) {
            if (mc.player.hasVehicle()) return; // riding sends rotation by another path
            float[] look = plan.rotation() != null ? plan.rotation() : AutoUtil.angles(mc.player, plan.hit().getPos());
            // Shortest turn from the real yaw: a wrapped yaw would look like a huge snap.
            float[] next = {yaw + MathHelper.wrapDegrees(look[0] - yaw), MathHelper.clamp(look[1], -90, 90)};
            float slack = plan.bucket() ? 0.5f : 10; // a bucket follows the exact ray
            if (spoof == null || !target.equals(spoofPos)
                    || Math.abs(MathHelper.wrapDegrees(next[0] - spoof[0])) > slack || Math.abs(next[1] - spoof[1]) > slack
                    || !plan.bucket() && before.isReplaceable() && !Placement.yields(mc, target, want, plan, spoof[0], spoof[1])) {
                spoof = next;
                spoofPos = target;
                held = 0;
                return;
            }
            // The server must tick after the look packet before it sees the new head yaw.
            if (++held < Math.round(hold.get())) return;
            send = spoof;
        } else {
            spoof = null;
            boolean onTarget = AutoUtil.turn(mc.player, plan.hit().getPos(), turnSpeed.get());
            if (!onTarget || !aimed) {
                aimed = onTarget;
                return;
            }
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
        }

        mc.player.getInventory().setSelectedSlot(plan.slot());
        // Slabs and click-to-adjust blocks need several clicks (note blocks up to 24).
        int limit = before.isReplaceable() ? 3 : 30;
        // The client's own block prediction must use the same rotation as the server.
        if (send != null) {
            mc.player.setYaw(send[0]);
            mc.player.setPitch(send[1]);
        }
        boolean accepted;
        if (plan.bucket()) {
            // The server traces the bucket along the look, so check that same ray first.
            var ray = mc.player.raycast(mc.player.getBlockInteractionRange(), 1f, false);
            accepted = ray instanceof net.minecraft.util.hit.BlockHitResult b
                    && b.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK
                    && b.getBlockPos().equals(plan.hit().getBlockPos()) && b.getSide() == plan.hit().getSide()
                    && mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND).isAccepted();
        } else {
            accepted = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, plan.hit()).isAccepted();
        }
        if (accepted) mc.player.swingHand(Hand.MAIN_HAND);
        if (debug.get()) {
            LOG.info("click {} pos={} target={} yaw={} pitch={} face={} hitVec={} accepted={}",
                    want.getBlock(), target, want, mc.player.getYaw(), mc.player.getPitch(),
                    plan.hit().getSide(), plan.hit().getPos(), accepted);
        }
        if (send != null) {
            mc.player.setYaw(yaw);
            mc.player.setPitch(pitch);
        }
        if (accepted && (before.isReplaceable() || plan.bucket())) {
            checks.put(target, new Check(want, time + 20, send != null, plan.bucket()));
            cooldown.put(target, time + 8); // no double place while the server answers
        }
        // A position that keeps failing (server refuses) is left alone for a while.
        if (attempts.merge(target, 1, Integer::sum) >= limit) {
            attempts.remove(target);
            cooldown.put(target, time + 100);
        }
        target = null;
        requested = null;
        spoof = null;
        aimed = sneaking = false;
        wait = Math.round(delay.get()) + ThreadLocalRandom.current().nextInt(Math.round(jitter.get()) + 1);
    }

    /** Compares what the server kept with what the schematic wanted. */
    private void verify(MinecraftClient mc) {
        if (mc.world == null) {
            checks.clear();
            return;
        }
        var it = checks.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            Check c = e.getValue();
            if (c.due() > time) continue;
            it.remove();
            BlockState real = mc.world.getBlockState(e.getKey());
            boolean ok = c.bucket() ? Placement.fluidStep(real, c.want()) == null
                    : Placement.matches(real, c.want()) || Placement.halfSlab(real, c.want());
            if (debug.get()) LOG.info("result pos={} target={} actual={} ok={}", e.getKey(), c.want(), real, ok);
            if (!ok) cooldown.put(e.getKey(), time + 100);
            if (!c.silent()) continue;
            failures = ok ? 0 : failures + 1;
            if (failures >= 3) {
                // Never start turning the camera by surprise: stop and let the player choose.
                failures = 0;
                spoofRejected = true;
                checks.clear();
                disable();
                spoof = null;
                target = requested = null;
                AutoUtil.say("Server rejected 3 silent placements. Try Rotation mode: Strict.");
                return;
            }
        }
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
