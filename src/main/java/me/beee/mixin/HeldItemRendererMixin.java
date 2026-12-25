package me.beee.mixin;

import me.beee.module.CustomHandModule;
import me.beee.module.ModuleManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Unique
    private boolean beee$pushed;

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void beee$offset(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                             float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                             OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        CustomHandModule m = ModuleManager.HAND;
        beee$pushed = m.isToggled();
        if (!beee$pushed) return;
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == Arm.RIGHT ? 1 : -1;
        matrices.push();
        matrices.translate(side * m.x.get() / 100f, m.y.get() / 100f, -m.z.get() / 100f);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void beee$restore(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                              float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                              OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        if (beee$pushed) matrices.pop();
        beee$pushed = false;
    }
}
