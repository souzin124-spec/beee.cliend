package me.beee.mixin;

import me.beee.module.AnimationsModule;
import me.beee.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "getHandSwingDuration", at = @At("RETURN"), cancellable = true)
    private void beee$slowSwing(CallbackInfoReturnable<Integer> cir) {
        AnimationsModule m = ModuleManager.ANIMATIONS;
        // Identity check keeps the integrated server's player entity untouched.
        if (m.isToggled() && m.slowSwing.get() && (Object) this == MinecraftClient.getInstance().player) {
            cir.setReturnValue(Math.round(cir.getReturnValueI() * m.slowness.get()));
        }
    }
}
