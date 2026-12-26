package com.jamesembedded.blockfall;

/**
 * The block art, drawn in code as 16x16 pixel tiles. Every tile is original:
 * nothing is copied from another game. No Android imports, so the tiles can be
 * previewed on a desktop.
 */
public final class Textures {
    public static final int N = 16;

    private Textures() {}

    /** ARGB pixels for one block kind, row by row. */
    public static int[] make(int kind) {
        int[] out = new int[N * N];
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++) out[y * N + x] = 0xFF000000 | pixel(kind, x, y);
        return out;
    }

    private static int pixel(int kind, int x, int y) {
        int c;
        switch (kind) {
            case Game.DIRT:
                c = grain(0x8A5A32, x, y, 1);
                if (noise(x, y, 11) % 9 == 0) c = 0x5C3A1D; // pebbles
                break;
            case Game.LEAF:
                c = grain(0x3E9B3A, x, y, 2);
                if (noise(x, y, 21) % 5 == 0) c = 0x74CE5E;
                else if (noise(x, y, 22) % 11 == 0) c = 0x1F5E22;
                break;
            case Game.SAND:
                c = grain(0xE6CB7A, x, y, 3);
                if ((y + (x / 4) % 2) % 4 == 3) c = shade(c, -26); // ripples
                break;
            case Game.ICE:
                c = grain(0x63B8EC, x, y, 4);
                if ((x + y) % 8 == 3 || (x + y) % 8 == 4) c = 0xC4E9FF; // shine
                break;
            case Game.BRICK:
                c = grain(0xB8432E, x, y, 5);
                if (y % 4 == 3 || x % 8 == ((y / 4) % 2 == 0 ? 7 : 3)) c = 0xDCD2C2; // mortar
                break;
            case Game.STONE:
            case Game.CRACKED:
            case Game.GOLD:
                c = grain(0x8C9096, x, y, 6);
                if (noise(x / 2, y / 2, 61) % 4 == 0) c = shade(c, -24);
                if (kind == Game.CRACKED && crack(x, y)) c = 0x25272B;
                if (kind == Game.GOLD && noise(x / 2, y / 2, 81) % 4 == 0)
                    c = (x % 2 == 0 && y % 2 == 0) ? 0xFFF4A8 : 0xFFCB3D; // nuggets
                break;
            default: // BOMB
                c = grain(0x2C2C36, x, y, 9);
                if (y >= 6 && y <= 9) c = 0xD63B3B;
                if (y <= 2 && x >= 7 && x <= 8) c = 0xFFE066; // fuse spark
                if (y == 3 && x >= 7 && x <= 8) c = 0xB98A4A;
                return edge(c, x, y, 14, 30);
        }
        return edge(c, x, y, 26, 38);
    }

    /** Column of the crack in each row; -1 where it has not reached. */
    private static final int[] CRACK = {-1, 5, 5, 6, 7, 7, 6, 7, 8, 9, 9, 8, 9, 10, 10, -1};

    /** A jagged line running down the block, with one branch off to the left. */
    private static boolean crack(int x, int y) {
        if (x == CRACK[y] || (y >= 5 && y <= 9 && x == CRACK[y] + 1)) return true;
        return y >= 7 && y <= 10 && x == 12 - y;
    }

    /** Lighter top and left edge, darker bottom and right edge, so blocks look solid. */
    private static int edge(int c, int x, int y, int light, int dark) {
        if (x == N - 1 || y == N - 1) return shade(c, -dark);
        if (x == 0 || y == 0) return shade(c, light);
        return c;
    }

    private static int grain(int base, int x, int y, int seed) {
        return shade(base, (noise(x, y, seed) % 4) * 7 - 10);
    }

    private static int noise(int x, int y, int seed) {
        int v = x * 374761393 + y * 668265263 + seed * 1442695041;
        v = (v ^ (v >>> 13)) * 1274126177;
        return (v ^ (v >>> 16)) & 0x7FFFFFFF;
    }

    private static int shade(int rgb, int d) {
        int r = clamp(((rgb >> 16) & 255) + d), g = clamp(((rgb >> 8) & 255) + d), b = clamp((rgb & 255) + d);
        return (r << 16) | (g << 8) | b;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }
}
