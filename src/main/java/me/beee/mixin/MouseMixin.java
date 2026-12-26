package me.beee.mixin;

import me.beee.combat.Combat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mouse.tick runs every frame, even for touch input, which keeps aiming smooth. */
@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void beee$aim(CallbackInfo ci) {
        Combat.AIM.frame(MinecraftClient.getInstance());
    }
}
