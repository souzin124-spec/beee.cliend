package me.beee.mixin;

import me.beee.auto.Auto;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reports the placement rotation to the server; the view is restored before anything renders. */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    @Unique
    private float[] beee$view;

    @Inject(method = "sendMovementPackets", at = @At("HEAD"))
    private void beee$spoof(CallbackInfo ci) {
        float[] r = Auto.BUILD.serverRotation();
        if (r == null) return;
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        beee$view = new float[]{self.getYaw(), self.getPitch()};
        self.setYaw(r[0]);
        self.setPitch(r[1]);
    }

    @Inject(method = "sendMovementPackets", at = @At("RETURN"))
    private void beee$restoreView(CallbackInfo ci) {
        if (beee$view == null) return;
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        self.setYaw(beee$view[0]);
        self.setPitch(beee$view[1]);
        beee$view = null;
    }
}
