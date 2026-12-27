package me.beee.mixin;

import me.beee.auto.Auto;
import me.beee.combat.Combat;
import me.beee.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void beee$attack(CallbackInfoReturnable<Boolean> cir) {
        // In freecam a click would act from your body, somewhere you are not looking.
        if (ModuleManager.FREECAM.isToggled()) cir.setReturnValue(false);
        else Combat.beforeAttack((MinecraftClient) (Object) this);
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void beee$use(CallbackInfo ci) {
        if (ModuleManager.FREECAM.isToggled() || Auto.EASY_PLACE.use((MinecraftClient) (Object) this)) ci.cancel();
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void beee$mine(boolean breaking, CallbackInfo ci) {
        // Without an attack press the game would cancel the miner's progress every tick.
        if (ModuleManager.FREECAM.isToggled() || Auto.MINE.breaking()) ci.cancel();
    }
}
