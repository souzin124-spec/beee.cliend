package me.beee.player;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import me.beee.api.Category;
import me.beee.api.Setting;
import me.beee.api.SliderSetting;
import me.beee.module.Module;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.MovementType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Vec3d;

/** A practice dummy that exists only on your client. The server never hears about it. */
public final class FakePlayerModule extends Module {
    private static final int ID = -73_555; // negative ids are never used by servers
    private static final float MAX_HEALTH = 20;

    public final Setting<Boolean> moving = add(new Setting<>("Move around", "", false));
    public final Setting<Boolean> health = add(new Setting<>("Health", "", true));
    public final Setting<Boolean> knockback = add(new Setting<>("Knockback", "", true));
    public final SliderSetting damage = (SliderSetting) add(new SliderSetting("Damage per hit", "", 4, 1, 20, 1));

    private OtherClientPlayerEntity dummy;
    private ClientWorld world;
    private Vec3d home;
    private Vec3d push = Vec3d.ZERO;
    private double fall, angle;

    public FakePlayerModule() {
        super("Fake Player", "Client-side practice dummy", Category.PLAYER);
    }

    public void registerEvents() {
        AttackEntityCallback.EVENT.register((player, w, hand, entity, hit) -> {
            if (!w.isClient() || entity != dummy) return ActionResult.PASS;
            hit();
            return ActionResult.FAIL; // FAIL sends no packet
        });
        UseEntityCallback.EVENT.register((player, w, hand, entity, hit) ->
                w.isClient() && entity == dummy ? ActionResult.FAIL : ActionResult.PASS);
    }

    @Override
    public void onDisable() {
        if (dummy != null && world != null) world.removeEntity(ID, Entity.RemovalReason.DISCARDED);
        dummy = null;
        world = null;
    }

    public void tick(MinecraftClient mc) {
        if (!isToggled() || mc.world == null || mc.player == null || mc.isPaused()) return;
        if (dummy == null || world != mc.world) spawn(mc);

        Vec3d walk = Vec3d.ZERO;
        if (moving.get()) {
            angle += 0.06;
            Vec3d to = home.add(Math.cos(angle) * 2.5, 0, Math.sin(angle) * 2.5).subtract(dummy.getX(), 0, dummy.getZ());
            double len = Math.sqrt(to.x * to.x + to.z * to.z);
            if (len > 0.01) walk = new Vec3d(to.x, 0, to.z).multiply(Math.min(0.18, len) / len);
        }
        fall = (fall - 0.08) * 0.98;
        double beforeX = dummy.getX(), beforeZ = dummy.getZ();
        dummy.move(MovementType.SELF, new Vec3d(walk.x + push.x, fall, walk.z + push.z));
        if (dummy.isOnGround()) fall = 0;
        push = push.multiply(dummy.isOnGround() ? 0.55 : 0.91);

        if (walk.lengthSquared() > 1.0E-4) {
            float yaw = (float) Math.toDegrees(Math.atan2(-walk.x, walk.z));
            dummy.setYaw(yaw);
            dummy.setHeadYaw(yaw);
            dummy.setBodyYaw(yaw);
        }
        float speed = (float) Math.min(1, Math.hypot(dummy.getX() - beforeX, dummy.getZ() - beforeZ) * 4);
        dummy.limbAnimator.updateLimbs(speed, 0.4f, 1f);
    }

    private void spawn(MinecraftClient mc) {
        onDisable();
        world = mc.world;
        UUID uuid = UUID.nameUUIDFromBytes("beee:dummy".getBytes(StandardCharsets.UTF_8));
        dummy = new OtherClientPlayerEntity(world, new GameProfile(uuid, "BeeeDummy"));
        dummy.setId(ID);
        double yaw = Math.toRadians(mc.player.getYaw());
        home = new Vec3d(mc.player.getX() - Math.sin(yaw) * 3, mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 3);
        dummy.setPosition(home.x, home.y, home.z);
        float facing = mc.player.getYaw() + 180;
        dummy.setYaw(facing);
        dummy.setHeadYaw(facing);
        dummy.setBodyYaw(facing);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            dummy.equipStack(slot, mc.player.getEquippedStack(slot).copy());
        }
        dummy.setHealth(MAX_HEALTH);
        push = Vec3d.ZERO;
        fall = 0;
        angle = 0;
        world.addEntity(dummy);
    }

    private void hit() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || world == null || dummy.hurtTime > 0) return;
        dummy.hurtTime = dummy.maxHurtTime = 10;
        sound(SoundEvents.ENTITY_PLAYER_HURT);
        if (knockback.get()) {
            double yaw = Math.toRadians(mc.player.getYaw());
            double power = mc.player.isSprinting() ? 0.7 : 0.4;
            push = new Vec3d(-Math.sin(yaw) * power, 0, Math.cos(yaw) * power);
            fall = 0.38;
        }
        if (health.get()) {
            float left = dummy.getHealth() - damage.get();
            if (left <= 0) { // pretend a totem saved it
                left = MAX_HEALTH;
                mc.particleManager.addEmitter(dummy, ParticleTypes.TOTEM_OF_UNDYING, 30);
                sound(SoundEvents.ITEM_TOTEM_USE);
            }
            dummy.setHealth(left);
        }
    }

    private void sound(SoundEvent event) {
        world.playSoundClient(dummy.getX(), dummy.getY(), dummy.getZ(), event, SoundCategory.PLAYERS, 1, 1, false);
    }
}
