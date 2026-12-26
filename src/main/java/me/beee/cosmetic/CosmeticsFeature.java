package me.beee.cosmetic;

import me.beee.module.HaloModule;
import me.beee.module.ModuleManager;
import me.beee.module.WingsModule;
import me.beee.module.AnimationsModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/** Wings and halo, drawn in player model space (y points down, +z is the back, 1 = 16 pixels). */
public final class CosmeticsFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

    public CosmeticsFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        if (state.invisible || !ModuleManager.ANIMATIONS.isSelf(state.id)) return;
        if (ModuleManager.WINGS.isToggled()) wings(matrices, queue, state);
        if (ModuleManager.HALO.isToggled()) halo(matrices, queue);
    }

    private void wings(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state) {
        WingsModule m = ModuleManager.WINGS;
        var player = MinecraftClient.getInstance().player;
        boolean gliding = player != null && player.isGliding();
        float wave = (float) Math.sin(AnimationsModule.time() * m.speed.get() * Math.PI * 2);
        float sweep = gliding ? 5 + 4 * wave : 28 + 14 * wave; // degrees swept back
        float span = 1.5f * m.size.get();
        float height = span * WingMesh.aspect;

        for (int side : new int[]{1, -1}) {
            matrices.push();
            getContextModel().body.applyTransform(matrices);
            matrices.translate(side * 0.06f, 0.18f, state.isInSneakingPose ? 0.2f : 0.17f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * sweep));
            float wide = side * span;
            float top = -0.16f * height;
            queue.submitCustom(matrices, SolidLayer.LAYER, (entry, v) -> {
                for (WingMesh.Rect r : WingMesh.RECTS) {
                    float x0 = r.x0() * wide, x1 = r.x1() * wide;
                    float y0 = top + r.y0() * height, y1 = top + r.y1() * height;
                    put(v, entry, x0, y0, 0, r.color());
                    put(v, entry, x0, y1, 0, r.color());
                    put(v, entry, x1, y1, 0, r.color());
                    put(v, entry, x1, y0, 0, r.color());
                }
            });
            matrices.pop();
        }
    }

    private void halo(MatrixStack matrices, OrderedRenderCommandQueue queue) {
        HaloModule m = ModuleManager.HALO;
        matrices.push();
        float headY = getContextModel().head.originY / 16f;
        matrices.translate(0f, headY - 0.5f - m.height.get() / 16f, 0f);
        matrices.scale(m.size.get(), m.size.get(), m.size.get());
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(m.angle()));
        queue.submitCustom(matrices, SolidLayer.LAYER, (entry, v) -> HaloMesh.draw(v, entry));
        matrices.pop();
    }

    static void put(VertexConsumer v, MatrixStack.Entry e, float x, float y, float z, int color) {
        v.vertex(e.getPositionMatrix(), x, y, z).color(color);
    }
}
