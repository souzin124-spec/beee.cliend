package me.beee.mixin;

import me.beee.module.ModuleManager;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.ElytraFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ElytraFeatureRenderer.class)
public abstract class ElytraFeatureRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/BipedEntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void beee$hideElytra(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                 BipedEntityRenderState state, float limbAngle, float limbDistance, CallbackInfo ci) {
        if (ModuleManager.WINGS.isToggled() && state instanceof PlayerEntityRenderState p
                && ModuleManager.ANIMATIONS.isSelf(p.id)) {
            ci.cancel();
        }
    }
}
