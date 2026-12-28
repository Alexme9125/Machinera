package com.machinera.mhera.content;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class SaberMeshTest {
    private record Point(float x, float y, float z, int color) {}

    private static class Mesh extends ArrayList<Point> implements SaberMesh.Sink {
        @Override
        public void vertex(float x, float y, float z, int color, float nx, float ny, float nz) {
            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            assertEquals(1.0, nx * nx + ny * ny + nz * nz, 1e-5);
            add(new Point(x, y, z, color));
        }
    }

    @Test
    void opaqueCoreMeetsTheEmitterAndEndsInARoundedTip() {
        var hilt = new Mesh();
        var blade = new Mesh();
        SaberMesh.hilt(hilt);
        SaberMesh.core(blade);
        assertEquals(0, hilt.size() % 4);
        assertEquals(0, blade.size() % 4);
        assertTrue(blade.stream().allMatch(v -> v.color == 0xffffffff));
        var start = blade.stream().mapToDouble(Point::y).min().orElseThrow();
        assertEquals(hilt.stream().mapToDouble(Point::y).max().orElseThrow(), start);
        var tip = blade.stream().mapToDouble(Point::y).max().orElseThrow();
        assertTrue(tip - start > 14);
        assertTrue(
                blade.stream().filter(v -> v.y == tip).allMatch(v -> Math.hypot(v.x, v.z) < 1e-5));
        assertTrue(blade.stream().filter(v -> v.y == start).map(Point::z).distinct().count() >= 10);
    }

    @Test
    void redUsesTheSameProfileAndOpacityWithoutRecoloringTheNextBlade() {
        var red = new Mesh();
        var blue = new Mesh();
        var original = new Mesh();
        SaberMesh.halo(original, -5, 8, 4);
        SaberMesh.halo(red, -5, 8, 4, SaberMesh.Blade.RED);
        SaberMesh.halo(blue, -5, 8, 4, SaberMesh.Blade.BLUE);
        assertEquals(original, blue);
        assertEquals(blue.size(), red.size());
        for (int i = 0; i < blue.size(); i++) {
            Point a = blue.get(i), b = red.get(i);
            assertEquals(new Point(a.x, a.y, a.z, b.color), b);
            assertEquals(a.color >>> 24, b.color >>> 24);
            if (a.color == 0xffffffff) assertEquals(a.color, b.color);
            else {
                assertEquals(255, b.color >> 16 & 255);
                assertTrue((b.color & 255) < 200 && (b.color >> 8 & 255) < 200);
            }
        }
        var off = new Mesh();
        SaberMesh.halo(off, 0, 0, 0, SaberMesh.Blade.OFF);
        assertTrue(off.isEmpty());
    }

    @Test
    void haloHasWhiteCenterBlueFalloffAndTransparentEdgeEvenWhenViewedEndOn() {
        for (float x : new float[] {-6, 0, 6})
            for (float z : new float[] {0, 12}) {
                var glow = new Mesh();
                SaberMesh.halo(glow, x, 30, z);
                assertEquals(0, glow.size() % 4);
                assertTrue(glow.stream().anyMatch(v -> v.color == 0xffffffff));
                assertTrue(glow.stream().anyMatch(v -> (v.color >>> 24) == 0));
                assertTrue(
                        glow.stream()
                                .anyMatch(
                                        v -> {
                                            int a = v.color >>> 24;
                                            return a > 0
                                                    && a < 255
                                                    && (v.color & 255) > (v.color >> 8 & 255)
                                                    && (v.color >> 8 & 255) > (v.color >> 16 & 255);
                                        }));
            }
    }
}
