package me.beee.player;

import me.beee.mixin.CameraAccessor;
import me.beee.mixin.GameRendererAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Turns world positions into HUD positions, so overlays need no depth test tricks. */
public final class Projector {
    private static final float NEAR = 0.05f;

    private final Vec3d camera;
    private final Quaternionf inverse;
    private final float focal;
    final int width, height;

    public Projector(MinecraftClient mc, float tickProgress) {
        Camera cam = mc.gameRenderer.getCamera();
        camera = ((CameraAccessor) cam).beee$pos();
        inverse = new Quaternionf(cam.getRotation()).conjugate();
        width = mc.getWindow().getScaledWidth();
        height = mc.getWindow().getScaledHeight();
        float fov = ((GameRendererAccessor) mc.gameRenderer).beee$fov(cam, tickProgress, true);
        focal = (float) (height / 2.0 / Math.tan(Math.toRadians(fov) / 2));
    }

    /** Camera space: x right, y up, -z forward. */
    private Vector3f view(double x, double y, double z) {
        return inverse.transform(new Vector3f((float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z)));
    }

    private float[] screen(Vector3f v) {
        return new float[]{width / 2f + v.x / -v.z * focal, height / 2f - v.y / -v.z * focal};
    }

    /** HUD position, or null when behind the camera. */
    public float[] project(double x, double y, double z) {
        Vector3f v = view(x, y, z);
        return v.z > -NEAR ? null : screen(v);
    }

    public void line(DrawContext c, double x0, double y0, double z0, double x1, double y1, double z1, int color) {
        segment(c, view(x0, y0, z0), view(x1, y1, z1), color);
    }

    public void box(DrawContext c, double x0, double y0, double z0, double x1, double y1, double z1, int color) {
        Vector3f[] p = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            p[i] = view((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1);
        }
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) == 0) segment(c, p[i], p[i | bit], color);
            }
        }
    }

    /** From the crosshair to a point, even one behind you. */
    void tracer(DrawContext c, double x, double y, double z, int color) {
        segment(c, new Vector3f(0, 0, -NEAR * 2), view(x, y, z), color);
    }

    private void segment(DrawContext c, Vector3f a, Vector3f b, int color) {
        if (a.z > -NEAR && b.z > -NEAR) return;
        if (a.z > -NEAR) a = new Vector3f(a).lerp(b, (-NEAR - a.z) / (b.z - a.z));
        if (b.z > -NEAR) b = new Vector3f(b).lerp(a, (-NEAR - b.z) / (a.z - b.z));
        float[] s = screen(a), e = screen(b);
        // Liang-Barsky clip to the screen, so huge off-screen coordinates never reach the GUI.
        float dx = e[0] - s[0], dy = e[1] - s[1], t0 = 0, t1 = 1;
        float[] p = {-dx, dx, -dy, dy}, q = {s[0], width - s[0], s[1], height - s[1]};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) return;
            } else {
                float t = q[i] / p[i];
                if (p[i] < 0) t0 = Math.max(t0, t);
                else t1 = Math.min(t1, t);
            }
        }
        if (t0 >= t1) return;
        int length = Math.round((float) Math.hypot(dx, dy) * (t1 - t0));
        if (length < 1) return;
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(s[0] + dx * t0, s[1] + dy * t0);
        c.getMatrices().rotate((float) Math.atan2(dy, dx));
        c.fill(0, 0, length, 1, color);
        c.getMatrices().popMatrix();
    }
}
