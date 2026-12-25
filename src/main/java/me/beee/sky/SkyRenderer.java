package me.beee.sky;

import java.util.HashMap;
import java.util.Map;
import me.beee.module.ModuleManager;
import me.beee.module.SkyModule;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws a large textured cube around the camera after entities. It is depth tested,
 * so terrain stays in front and only sky pixels are covered.
 */
public final class SkyRenderer {
    private static final Map<Identifier, RenderLayer> LAYERS = new HashMap<>();

    private SkyRenderer() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(SkyRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        SkyModule sky = ModuleManager.SKY;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!sky.isToggled() || mc.world == null || context.consumers() == null) return;
        if (mc.world.getRegistryKey() != World.OVERWORLD) return;

        long dayTime = Math.floorMod(mc.world.getTimeOfDay(), 24000L);
        // Stays inside the far plane (cube corners included) and beyond loaded terrain.
        float r = mc.options.getViewDistance().getValue() * 32f;

        for (SkyLayer layer : SkyPackManager.layers(sky.pack.get())) {
            int alpha = Math.round(255 * layer.alpha((int) dayTime) * sky.opacity.get() / 100f);
            if (alpha <= 3) continue;

            MatrixStack m = context.matrices();
            m.push();
            if (sky.rotate.get() && layer.rotate()) {
                float angle = dayTime / 24000f * 360f * layer.speed();
                Vector3f axis = new Vector3f(layer.ax(), layer.ay(), layer.az()).normalize();
                m.multiply(new Quaternionf().rotationAxis((float) Math.toRadians(angle), axis.x, axis.y, axis.z));
            }
            VertexConsumer v = context.consumers().getBuffer(layerFor(layer.texture()));
            // Face order and rotations follow the OptiFine 3x2 sheet.
            m.push();
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90));
            m.multiply(RotationAxis.NEGATIVE_Z.rotationDegrees(90));
            face(v, m, 4, r, alpha);
            m.push();
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90));
            face(v, m, 1, r, alpha);
            m.pop();
            m.push();
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90));
            face(v, m, 0, r, alpha);
            m.pop();
            for (int side : new int[]{5, 2, 3}) {
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(90));
                face(v, m, side, r, alpha);
            }
            m.pop();
            m.pop();
        }
    }

    private static RenderLayer layerFor(Identifier texture) {
        return LAYERS.computeIfAbsent(texture, id -> RenderLayer.of("beee_sky",
                RenderSetup.builder(RenderPipelines.POSITION_TEX_COLOR_END_SKY)
                        .texture("Sampler0", id).translucent().expectedBufferSize(1536).build()));
    }

    private static void face(VertexConsumer v, MatrixStack m, int side, float r, int alpha) {
        Matrix4f p = m.peek().getPositionMatrix();
        float u = (side % 3) / 3f, t = (side / 3) / 2f;
        int color = (alpha << 24) | 0xFFFFFF;
        v.vertex(p, -r, -r, -r).texture(u, t).color(color);
        v.vertex(p, -r, -r, r).texture(u, t + 0.5f).color(color);
        v.vertex(p, r, -r, r).texture(u + 1 / 3f, t + 0.5f).color(color);
        v.vertex(p, r, -r, -r).texture(u + 1 / 3f, t).color(color);
    }
}
