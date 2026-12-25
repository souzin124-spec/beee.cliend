package me.beee.cosmetic;

import me.beee.module.HaloModule;
import me.beee.module.ModuleManager;
import me.beee.module.WingsModule;
import me.beee.module.AnimationsModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/** Wings and halo, drawn in player model space (y points down, +z is the back, 1 = 16 pixels). */
public final class CosmeticsFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final Identifier WINGS = Identifier.of("beee", "textures/cosmetic/wings.png");
    private static final Identifier WHITE = Identifier.of("beee", "textures/cosmetic/white.png");

    public CosmeticsFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        if (state.invisible || !ModuleManager.ANIMATIONS.isSelf(state.id)) return;
        if (ModuleManager.WINGS.isToggled()) wings(matrices, queue, light, state);
        if (ModuleManager.HALO.isToggled()) halo(matrices, queue);
    }

    private void wings(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state) {
        WingsModule m = ModuleManager.WINGS;
        var player = MinecraftClient.getInstance().player;
        boolean gliding = player != null && player.isGliding();
        float wave = (float) Math.sin(AnimationsModule.time() * m.speed.get() * Math.PI * 2);
        float sweep = gliding ? 5 + 4 * wave : 28 + 14 * wave; // degrees swept back
        float span = 1.5f * m.size.get();
        float height = span * 246f / 396f;

        for (int side : new int[]{1, -1}) {
            matrices.push();
            getContextModel().body.applyTransform(matrices);
            matrices.translate(side * 0.06f, 0.18f, state.isInSneakingPose ? 0.2f : 0.17f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * sweep));
            // Texture pixels: each half is 396 wide; the wing root is at its inner edge.
            float rootU = (side == 1 ? 416 : 434) / 850f;
            float tipU = (side == 1 ? 20 : 829) / 850f;
            float tipX = side * span;
            float top = -0.16f * height;
            float bottom = top + height;
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(WINGS), (entry, v) -> {
                put(v, entry, 0, top, 0, rootU, 0, 0xFFFFFFFF, light, 0, 0, 1);
                put(v, entry, 0, bottom, 0, rootU, 246 / 255f, 0xFFFFFFFF, light, 0, 0, 1);
                put(v, entry, tipX, bottom, 0, tipU, 246 / 255f, 0xFFFFFFFF, light, 0, 0, 1);
                put(v, entry, tipX, top, 0, tipU, 0, 0xFFFFFFFF, light, 0, 0, 1);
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
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(WHITE), (entry, v) -> HaloMesh.draw(v, entry));
        matrices.pop();
    }

    static void put(VertexConsumer v, MatrixStack.Entry e, float x, float y, float z, float u, float t,
                    int color, int light, float nx, float ny, float nz) {
        v.vertex(e.getPositionMatrix(), x, y, z).color(color).texture(u, t)
                .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
    }

    static int fullBright() {
        return LightmapTextureManager.MAX_LIGHT_COORDINATE;
    }
}
