package me.beee.cosmetic;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;

/** Low-poly ship's-wheel halo: a ring, eight spokes and nine golden balls. */
final class HaloMesh {
    static final float TIP = 0.52f;
    private static final float OUTER = 0.38f, INNER = 0.33f, HALF = 0.025f;

    private HaloMesh() {
    }

    static void draw(VertexConsumer v, MatrixStack.Entry e) {
        int segments = 24;
        for (int i = 0; i < segments; i++) {
            float a = (float) (i * Math.PI * 2 / segments), b = (float) ((i + 1) * Math.PI * 2 / segments);
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
            quad(v, e, 0, -1, 0, ca * INNER, -HALF, sa * INNER, ca * OUTER, -HALF, sa * OUTER,
                    cb * OUTER, -HALF, sb * OUTER, cb * INNER, -HALF, sb * INNER);
            quad(v, e, 0, 1, 0, ca * INNER, HALF, sa * INNER, ca * OUTER, HALF, sa * OUTER,
                    cb * OUTER, HALF, sb * OUTER, cb * INNER, HALF, sb * INNER);
            for (float r : new float[]{OUTER, INNER}) {
                float out = r == OUTER ? 1 : -1;
                quad(v, e, out * ca, 0, out * sa, ca * r, -HALF, sa * r, ca * r, HALF, sa * r,
                        cb * r, HALF, sb * r, cb * r, -HALF, sb * r);
            }
        }
        for (int i = 0; i < 8; i++) {
            float a = (float) (i * Math.PI / 4);
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            float px = -s * 0.022f, pz = c * 0.022f, h = 0.018f;
            float x = c * TIP, z = s * TIP;
            quad(v, e, 0, -1, 0, px, -h, pz, x + px, -h, z + pz, x - px, -h, z - pz, -px, -h, -pz);
            quad(v, e, 0, 1, 0, px, h, pz, x + px, h, z + pz, x - px, h, z - pz, -px, h, -pz);
            quad(v, e, -s, 0, c, px, -h, pz, x + px, -h, z + pz, x + px, h, z + pz, px, h, pz);
            quad(v, e, s, 0, -c, -px, -h, -pz, x - px, -h, z - pz, x - px, h, z - pz, -px, h, -pz);
            ball(v, e, x, 0, z, 0.07f);
        }
        ball(v, e, 0, 0, 0, 0.08f);
    }

    private static void ball(VertexConsumer v, MatrixStack.Entry e, float x, float y, float z, float r) {
        int lat = 6, lon = 10;
        for (int i = 0; i < lat; i++) {
            double p = Math.PI * i / lat, q = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double a = Math.PI * 2 * j / lon, b = Math.PI * 2 * (j + 1) / lon;
                float[][] n = {dir(p, a), dir(q, a), dir(q, b), dir(p, b)};
                for (float[] d : n) vertex(v, e, x + d[0] * r, y + d[1] * r, z + d[2] * r, d[0], d[1], d[2]);
            }
        }
    }

    private static float[] dir(double polar, double around) {
        return new float[]{(float) (Math.sin(polar) * Math.cos(around)), (float) -Math.cos(polar),
                (float) (Math.sin(polar) * Math.sin(around))};
    }

    private static void quad(VertexConsumer v, MatrixStack.Entry e, float nx, float ny, float nz, float... p) {
        for (int i = 0; i < 12; i += 3) vertex(v, e, p[i], p[i + 1], p[i + 2], nx, ny, nz);
    }

    /** Gold with a baked highlight; model space y points down, so "up" is -y. */
    private static void vertex(VertexConsumer v, MatrixStack.Entry e, float x, float y, float z,
                               float nx, float ny, float nz) {
        float lit = Math.max(0, nx * 0.4f - ny * 0.8f + nz * 0.45f);
        float shine = lit * lit * lit * lit;
        int r = (int) Math.min(255, 110 + 130 * lit + 40 * shine);
        int g = (int) Math.min(255, 66 + 102 * lit + 50 * shine);
        int b = (int) Math.min(255, 22 + 48 * lit + 60 * shine);
        CosmeticsFeature.put(v, e, x, y, z, 0.5f, 0.5f, 0xFF000000 | r << 16 | g << 8 | b,
                CosmeticsFeature.fullBright(), nx, ny, nz);
    }
}
