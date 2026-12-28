package me.beee.mixin;

import me.beee.auto.Auto;
import me.beee.module.ModuleManager;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps your body still while the movement keys drive the free camera. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void beee$holdStill(CallbackInfo ci) {
        if (ModuleManager.FREECAM.isToggled()) {
            this.playerInput = PlayerInput.DEFAULT;
            this.movementVector = Vec2f.ZERO;
        }
        if (Auto.BUILD.sneaking()) {
            PlayerInput in = this.playerInput;
            this.playerInput = new PlayerInput(in.forward(), in.backward(), in.left(), in.right(), in.jump(), true, false);
        }
    }
}
