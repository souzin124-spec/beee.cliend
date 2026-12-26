package me.beee.combat;

import java.util.List;
import java.util.Set;
import me.beee.api.Category;
import me.beee.api.ListSetting;
import me.beee.module.ModuleManager;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Turns toward the nearest player while a weapon is held and the target is in plain sight. */
public final class AimModule extends Module {
    public final SliderSetting range = (SliderSetting) add(new SliderSetting("Range", "Blocks", 4.5f, 2, 8, 0.5f));
    public final SliderSetting speed = (SliderSetting) add(new SliderSetting("Speed", "Degrees per second", 240, 30, 900, 10));
    public final SliderSetting fov = (SliderSetting) add(new SliderSetting("FOV", "Only targets inside this angle", 180, 30, 360, 10));

    public final ListSetting held = (ListSetting) add(new ListSetting("Aim while holding",
            Set.of("swords", "axes", "maces", "spears", "tridents"),
            () -> List.of("swords", "axes", "maces", "spears", "tridents", "empty hand", "anything"),
            id -> Character.toUpperCase(id.charAt(0)) + id.substring(1)));

    private long last = System.nanoTime();

    public AimModule() {
        super("Aim", "Aims at the nearest visible player", Category.COMBAT);
    }

    private boolean allowed(ItemStack s) {
        Set<String> on = held.get();
        return on.contains("anything")
                || on.contains("empty hand") && s.isEmpty()
                || on.contains("swords") && s.isIn(ItemTags.SWORDS)
                || on.contains("axes") && s.isIn(ItemTags.AXES)
                || on.contains("maces") && s.isOf(Items.MACE)
                || on.contains("spears") && s.isIn(SwapModule.SPEARS)
                || on.contains("tridents") && s.isOf(Items.TRIDENT);
    }

    /** Called once per frame. */
    public void frame(MinecraftClient mc) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1_000_000_000f);
        last = now;
        if (!isToggled() || !CombatUtil.ready(mc) || mc.isPaused()) return;
        ClientPlayerEntity player = mc.player;
        if (!allowed(player.getMainHandStack()) || player.isUsingItem()
                || ModuleManager.FREECAM.isToggled() || ModuleManager.FREELOOK.isToggled()) return;
        PlayerEntity target = CombatUtil.nearest(mc, range.get());
        if (target == null) return;
        Vec3d point = visiblePoint(mc, target);
        if (point == null) return; // behind cover: wait

        Vec3d d = point.subtract(player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        float yawDiff = MathHelper.wrapDegrees(yaw - player.getYaw());
        float pitchDiff = pitch - player.getPitch();
        if (Math.abs(yawDiff) > fov.get() / 2) return;

        float length = (float) Math.hypot(yawDiff, pitchDiff);
        if (length < 0.5f) return;
        float step = Math.min(1, speed.get() * dt / length);
        player.setYaw(player.getYaw() + yawDiff * step);
        player.setPitch(MathHelper.clamp(player.getPitch() + pitchDiff * step, -90, 90));
    }

    /** Chest first, then head, then legs. */
    private static Vec3d visiblePoint(MinecraftClient mc, PlayerEntity target) {
        Vec3d eye = mc.player.getEyePos();
        double height = target.getBoundingBox().maxY - target.getY();
        for (double part : new double[]{0.65, 0.88, 0.2}) {
            Vec3d point = new Vec3d(target.getX(), target.getY() + height * part, target.getZ());
            if (mc.world.raycast(new RaycastContext(eye, point, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, mc.player)).getType() == HitResult.Type.MISS) {
                return point;
            }
        }
        return null;
    }
}
