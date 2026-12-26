package me.beee.mixin;

import me.beee.module.AnimationsModule;
import me.beee.module.ModuleManager;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "setupTransforms(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;FF)V",
            at = @At("TAIL"))
    private void beee$spin(LivingEntityRenderState state, MatrixStack matrices, float bodyYaw, float baseHeight,
                           CallbackInfo ci) {
        AnimationsModule m = ModuleManager.ANIMATIONS;
        if (m.isToggled() && m.spin.get() && state instanceof PlayerEntityRenderState p && m.isSelf(p.id)) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((AnimationsModule.time() * m.spinSpeed.get()) % 360));
        }
    }

    @Inject(method = "hasLabel(Lnet/minecraft/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
    private void beee$hideVanillaName(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> cir) {
        if (ModuleManager.NAMETAGS.isToggled() && ModuleManager.NAMETAGS.players.get() && entity instanceof PlayerEntity) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getMixColor", at = @At("RETURN"), cancellable = true)
    private void beee$tint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
        AnimationsModule m = ModuleManager.ANIMATIONS;
        if (m.isToggled() && !m.color.get().equals("Off") && state instanceof PlayerEntityRenderState p && m.isSelf(p.id)) {
            cir.setReturnValue(m.tint());
        }
    }
}
