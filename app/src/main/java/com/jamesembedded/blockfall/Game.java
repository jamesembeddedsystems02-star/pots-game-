package com.jamesembedded.blockfall;

import java.util.Random;

/**
 * The rules of Blockfall. No Android imports, so it runs in plain unit tests.
 *
 * A pair of blocks falls. Three or more touching blocks of the same basic kind
 * break. Whatever breaks next to a stone cracks it (a second time breaks it) and
 * next to gold collects it. A bomb blows up everything around it when it lands.
 */
public final class Game {
    public static final int COLS = 7, ROWS = 13;
    public static final int EMPTY = 0, DIRT = 1, LEAF = 2, SAND = 3, ICE = 4, BRICK = 5,
            STONE = 6, CRACKED = 7, GOLD = 8, BOMB = 9, KINDS = 10;

    /** Where the second block sits relative to the first: above, right, below, left. */
    private static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};

    /** grid[row][col], row 0 at the top. */
    public final int[][] grid = new int[ROWS][COLS];
    /** Blocks that are breaking right now (only while {@link #clearing}). */
    public final boolean[][] marked = new boolean[ROWS][COLS];

    public int px, py, orient, kindA, kindB, nextA, nextB;
    public int score, level = 1, blocksCleared, chain, pieces;
    public boolean clearing, over;

    private final Random rng;

    public Game(long seed) {
        rng = new Random(seed);
        rollNext();
        spawn();
    }

    public static boolean isBasic(int kind) {
        return kind >= DIRT && kind <= BRICK;
    }

    public int sx() { return px + DX[orient]; }
    public int sy() { return py + DY[orient]; }

    /** Milliseconds between gravity steps at the current level. */
    public int fallMs() {
        return Math.max(150, 800 - 45 * (level - 1));
    }

    public boolean move(int dx) {
        if (!playing() || !fits(px + dx, py, orient)) return false;
        px += dx;
        return true;
    }

    /** Turns clockwise. Next to a wall it nudges away; in a one-wide gap it swaps the two blocks. */
    public boolean rotate() {
        if (!playing()) return false;
        for (int turn = 1; turn <= 2; turn++) {
            int o = (orient + turn) & 3;
            for (int kick = 0; kick <= 1; kick++) {
                int x = px - kick * DX[o], y = py - kick * DY[o];
                if (fits(x, y, o)) {
                    px = x;
                    py = y;
                    orient = o;
                    return true;
                }
            }
        }
        return false;
    }

    /** One gravity step. Returns false when the pair could not move and was locked in place. */
    public boolean stepDown() {
        if (!playing()) return false;
        if (fits(px, py + 1, orient)) {
            py++;
            return true;
        }
        grid[py][px] = kindA;
        grid[sy()][sx()] = kindB;
        chain = 0;
        settle();
        afterSettle();
        return false;
    }

    public void hardDrop() {
        while (stepDown()) { /* keep falling */ }
    }

    /** The UI calls this when the break animation has finished. */
    public void finishClear() {
        if (!clearing) return;
        removeMarked();
        settle();
        afterSettle();
    }

    /** Where the two blocks would come to rest: {ax, ay, bx, by}. */
    public int[] landing() {
        int sx = sx(), sy = sy();
        if (sx != px) return new int[] {px, lowestFree(px), sx, lowestFree(sx)};
        int floor = lowestFree(px);
        return py > sy ? new int[] {px, floor, sx, floor - 1} : new int[] {px, floor - 1, sx, floor};
    }

    private boolean playing() {
        return !over && !clearing;
    }

    private boolean free(int x, int y) {
        return x >= 0 && x < COLS && y >= 0 && y < ROWS && grid[y][x] == EMPTY;
    }

    private boolean fits(int x, int y, int o) {
        return free(x, y) && free(x + DX[o], y + DY[o]);
    }

    private int lowestFree(int x) {
        int y = ROWS - 1;
        while (y >= 0 && grid[y][x] != EMPTY) y--;
        return y;
    }

    private int roll(boolean allowSpecial) {
        if (allowSpecial) {
            int r = rng.nextInt(100);
            if (level >= 2 && r < 3) return BOMB;
            if (r < 8) return GOLD;
            if (level >= 3 && r < 8 + Math.min(4 + level, 14)) return STONE;
        }
        return DIRT + rng.nextInt(level >= 5 ? 5 : 4);
    }

    private void rollNext() {
        nextA = roll(true);
        nextB = roll(isBasic(nextA)); // never two special blocks in one pair
    }

    private void spawn() {
        kindA = nextA;
        kindB = nextB;
        rollNext();
        px = COLS / 2;
        py = 1;
        orient = 0;
        pieces++;
        if (grid[0][px] != EMPTY || grid[1][px] != EMPTY) over = true;
    }

    /** Lets every block fall straight down until it rests on something. */
    private void settle() {
        for (int x = 0; x < COLS; x++) {
            int write = ROWS - 1;
            for (int y = ROWS - 1; y >= 0; y--) {
                int k = grid[y][x];
                if (k == EMPTY) continue;
                grid[y][x] = EMPTY;
                grid[write--][x] = k;
            }
        }
    }

    private void afterSettle() {
        if (mark()) {
            clearing = true;
            chain++;
        } else {
            clearing = false;
            spawn();
        }
    }

    /** Marks what breaks next. Returns false when nothing does. */
    private boolean mark() {
        boolean any = false;
        boolean[][] seen = new boolean[ROWS][COLS];
        int[] group = new int[ROWS * COLS];
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                int k = grid[y][x];
                if (k == BOMB) {
                    any = true;
                    for (int by = Math.max(0, y - 1); by <= Math.min(ROWS - 1, y + 1); by++)
                        for (int bx = Math.max(0, x - 1); bx <= Math.min(COLS - 1, x + 1); bx++)
                            if (grid[by][bx] != EMPTY) marked[by][bx] = true;
                } else if (isBasic(k) && !seen[y][x]) {
                    int size = 0;
                    group[size++] = y * COLS + x;
                    seen[y][x] = true;
                    for (int i = 0; i < size; i++) {
                        int cx = group[i] % COLS, cy = group[i] / COLS;
                        for (int d = 0; d < 4; d++) {
                            int nx = cx + DX[d], ny = cy + DY[d];
                            if (nx < 0 || nx >= COLS || ny < 0 || ny >= ROWS) continue;
                            if (seen[ny][nx] || grid[ny][nx] != k) continue;
                            seen[ny][nx] = true;
                            group[size++] = ny * COLS + nx;
                        }
                    }
                    if (size >= 3) {
                        any = true;
                        for (int i = 0; i < size; i++) marked[group[i] / COLS][group[i] % COLS] = true;
                    }
                }
            }
        }
        return any;
    }

    private void removeMarked() {
        // Everything that breaks shakes the blocks touching it, once per step.
        boolean[][] hit = new boolean[ROWS][COLS];
        for (int y = 0; y < ROWS; y++)
            for (int x = 0; x < COLS; x++)
                if (marked[y][x])
                    for (int d = 0; d < 4; d++) {
                        int nx = x + DX[d], ny = y + DY[d];
                        if (nx >= 0 && nx < COLS && ny >= 0 && ny < ROWS && !marked[ny][nx]) hit[ny][nx] = true;
                    }

        int points = 0, broken = 0;
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                int k = grid[y][x];
                if (marked[y][x]) {
                    marked[y][x] = false;
                    grid[y][x] = EMPTY;
                    points += k == GOLD ? 100 : 10;
                    broken++;
                } else if (hit[y][x]) {
                    if (k == STONE) {
                        grid[y][x] = CRACKED;
                    } else if (k == CRACKED) {
                        grid[y][x] = EMPTY;
                        points += 20;
                        broken++;
                    } else if (k == GOLD) {
                        grid[y][x] = EMPTY;
                        points += 100;
                        broken++;
                    }
                }
            }
        }
        score += points * chain;
        blocksCleared += broken;
        level = 1 + blocksCleared / 25;
    }
}
