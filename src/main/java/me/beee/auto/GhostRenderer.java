package me.beee.auto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

/** Draws missing schematic blocks as translucent models. Render thread only. */
final class GhostRenderer {
    private static final Random RANDOM = Random.create();

    private GhostRenderer() {
    }

    static void register() {
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(GhostRenderer::render);
    }

    /** False for chests, signs, beds, fluids...: the overlay shows their item icon instead. */
    static boolean hasModel(MinecraftClient mc, BlockState state) {
        if (state.getRenderType() != BlockRenderType.MODEL) return false;
        RANDOM.setSeed(42L);
        for (BlockModelPart part : mc.getBlockRenderManager().getModel(state).getParts(RANDOM)) {
            if (!part.getQuads(null).isEmpty()) return true;
            for (Direction d : Direction.values()) {
                if (!part.getQuads(d).isEmpty()) return true;
            }
        }
        return false;
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        SchematicModule schematic = Auto.SCHEMATIC;
        if (mc.world == null || mc.options.hudHidden || !schematic.isToggled() || !schematic.ghost.get()) return;
        Map<BlockPos, BlockState> ghosts = schematic.ghosts();
        if (ghosts.isEmpty()) return;

        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        VertexConsumerProvider consumers = context.consumers();
        RenderLayer layer = TexturedRenderLayers.getBlockTranslucentCull();
        VertexConsumer buffer = consumers.getBuffer(layer);
        float alpha = schematic.opacity.get() / 100f;

        List<Map.Entry<BlockPos, BlockState>> order = new ArrayList<>(ghosts.entrySet());
        Collections.reverse(order); // the map is nearest first, blending wants far first
        Map<BlockState, Boolean> drawable = new HashMap<>();
        for (var entry : order) {
            BlockPos pos = entry.getKey();
            BlockState state = entry.getValue();
            if (!drawable.computeIfAbsent(state, s -> hasModel(mc, s))) continue;
            matrices.push();
            matrices.translate(pos.getX() - camera.x + 0.5, pos.getY() - camera.y + 0.5, pos.getZ() - camera.z + 0.5);
            matrices.scale(0.998f, 0.998f, 0.998f); // avoids z-fighting with neighbours
            matrices.translate(-0.5, -0.5, -0.5);
            RANDOM.setSeed(state.getRenderingSeed(pos));
            for (BlockModelPart part : mc.getBlockRenderManager().getModel(state).getParts(RANDOM)) {
                quads(mc, matrices, buffer, pos, state, part.getQuads(null), alpha);
                for (Direction d : Direction.values()) {
                    BlockState next = ghosts.get(pos.offset(d));
                    if (next != null && next.isOpaqueFullCube()) continue; // hidden inner face
                    quads(mc, matrices, buffer, pos, state, part.getQuads(d), alpha);
                }
            }
            matrices.pop();
        }
        if (consumers instanceof VertexConsumerProvider.Immediate immediate) immediate.draw(layer);
    }

    private static void quads(MinecraftClient mc, MatrixStack matrices, VertexConsumer buffer, BlockPos pos,
            BlockState state, List<BakedQuad> quads, float alpha) {
        for (BakedQuad quad : quads) {
            int color = quad.hasTint() ? mc.getBlockColors().getColor(state, mc.world, pos, 0) : -1;
            buffer.quad(matrices.peek(), quad, (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f,
                    (color & 255) / 255f, alpha, LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    OverlayTexture.DEFAULT_UV);
        }
    }
}