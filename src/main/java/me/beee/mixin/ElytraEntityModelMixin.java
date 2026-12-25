package me.beee.mixin;

import me.beee.module.AnimationsModule;
import me.beee.module.ModuleManager;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.ElytraEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ElytraEntityModel.class)
public abstract class ElytraEntityModelMixin {
    @Shadow @Final private ModelPart leftWing;
    @Shadow @Final private ModelPart rightWing;

    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V", at = @At("TAIL"))
    private void beee$animate(BipedEntityRenderState state, CallbackInfo ci) {
        AnimationsModule m = ModuleManager.ANIMATIONS;
        if (!m.isToggled() || !(state instanceof PlayerEntityRenderState p) || !m.isSelf(p.id)) return;
        float wave = (float) Math.sin(AnimationsModule.time() * m.elytraSpeed.get() * Math.PI * 2);
        switch (m.elytra.get()) {
            case "Flap" -> {
                leftWing.roll -= 0.35f + 0.45f * wave;
                rightWing.roll += 0.35f + 0.45f * wave;
            }
            case "Wave" -> {
                leftWing.pitch += 0.3f * wave;
                rightWing.pitch -= 0.3f * wave;
            }
            case "Wide" -> {
                leftWing.roll -= 0.9f;
                rightWing.roll += 0.9f;
            }
            case "Folded" -> {
                leftWing.roll *= 0.3f;
                rightWing.roll *= 0.3f;
                leftWing.yaw *= 0.3f;
                rightWing.yaw *= 0.3f;
            }
            default -> {
            }
        }
    }
}
