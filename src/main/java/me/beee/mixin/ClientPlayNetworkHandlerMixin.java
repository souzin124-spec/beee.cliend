package me.beee.mixin;

import me.beee.combat.Combat;
import me.beee.combat.VelocityModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remembers your velocity before a knockback packet and scales the change afterwards.
 * The first call happens on the network thread and is ignored.
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Unique
    private Vec3d beee$before;

    @Unique
    private void beee$remember(boolean relevant) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.isOnThread()) return;
        beee$before = relevant && Combat.VELOCITY.isToggled() && mc.player != null ? mc.player.getVelocity() : null;
    }

    @Unique
    private void beee$apply() {
        MinecraftClient mc = MinecraftClient.getInstance();
        VelocityModule v = Combat.VELOCITY;
        if (beee$before != null && mc.player != null) {
            mc.player.setVelocity(v.scale(beee$before, mc.player.getVelocity()));
        }
        beee$before = null;
    }

    @Inject(method = "onEntityVelocityUpdate", at = @At("HEAD"))
    private void beee$beforeVelocity(EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        beee$remember(mc.player != null && packet.getEntityId() == mc.player.getId());
    }

    @Inject(method = "onEntityVelocityUpdate", at = @At("TAIL"))
    private void beee$afterVelocity(EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
        beee$apply();
    }

    @Inject(method = "onExplosion", at = @At("HEAD"))
    private void beee$beforeExplosion(ExplosionS2CPacket packet, CallbackInfo ci) {
        beee$remember(Combat.VELOCITY.explosions.get());
    }

    @Inject(method = "onExplosion", at = @At("TAIL"))
    private void beee$afterExplosion(ExplosionS2CPacket packet, CallbackInfo ci) {
        beee$apply();
    }
}
