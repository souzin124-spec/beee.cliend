package me.beee.mixin;

import me.beee.module.ModuleManager;
import me.beee.movement.CameraModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void beee$turnCamera(double dx, double dy, CallbackInfo ci) {
        CameraModule m = ModuleManager.activeCamera();
        if (m != null && (Object) this == MinecraftClient.getInstance().player) {
            m.turn(dx, dy);
            ci.cancel();
        }
    }
}
