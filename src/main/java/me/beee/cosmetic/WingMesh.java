package me.beee.cosmetic;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Wing shape as coloured rectangles, read from assets/beee/cosmetic/wing.txt. Root is the right edge. */
final class WingMesh {
    record Rect(float x0, float y0, float x1, float y1, int color) {
    }

    /** Coordinates are 0..1: x from the root outwards, y from the top down. */
    static final List<Rect> RECTS = new ArrayList<>();
    static float aspect = 0.62f;

    static {
        try (InputStream in = WingMesh.class.getResourceAsStream("/assets/beee/cosmetic/wing.txt");
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String[] size = r.readLine().split(" ");
            float w = Integer.parseInt(size[0]), h = Integer.parseInt(size[1]);
            aspect = h / w;
            for (String line; (line = r.readLine()) != null; ) {
                String[] p = line.split(" ");
                int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
                int rw = Integer.parseInt(p[2]), rh = Integer.parseInt(p[3]);
                RECTS.add(new Rect(1 - (x + rw) / w, y / h, 1 - x / w, (y + rh) / h,
                        0xFF000000 | Integer.parseInt(p[4], 16)));
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[beee] could not load wing shape: " + e);
        }
    }

    private WingMesh() {
    }
}
