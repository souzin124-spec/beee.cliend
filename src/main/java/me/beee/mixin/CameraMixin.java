package me.beee.mixin;

import me.beee.module.ModuleManager;
import me.beee.movement.CameraModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void beee$freeCamera(World area, Entity focused, boolean thirdPerson, boolean inverseView,
                                 float tickProgress, CallbackInfo ci) {
        CameraModule m = ModuleManager.activeCamera();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (m == null || mc.player == null) return;
        setRotation(m.yaw(), m.pitch());
        Vec3d p = m.position(mc, tickProgress);
        setPos(p.x, p.y, p.z);
    }
}
