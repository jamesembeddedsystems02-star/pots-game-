package com.jamesembedded.blockfall;

import static com.jamesembedded.blockfall.Game.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Random;
import org.junit.Test;

public class GameTest {

    /** A game with an empty board and a known falling pair. */
    private static Game game(int a, int b) {
        Game g = new Game(1);
        g.kindA = a;
        g.kindB = b;
        return g;
    }

    private static void finish(Game g) {
        while (g.clearing) g.finishClear();
    }

    @Test
    public void threeInARowBreakAndTheBlockAboveFalls() {
        Game g = game(DIRT, LEAF); // leaf sits on top of dirt
        g.grid[ROWS - 1][0] = DIRT;
        g.grid[ROWS - 1][1] = DIRT;
        g.move(-1);
        g.hardDrop();
        assertTrue(g.clearing);
        assertTrue(g.marked[ROWS - 1][0] && g.marked[ROWS - 1][1] && g.marked[ROWS - 1][2]);
        g.finishClear();
        assertFalse(g.clearing);
        assertEquals(30, g.score);
        assertEquals(EMPTY, g.grid[ROWS - 1][0]);
        assertEquals(LEAF, g.grid[ROWS - 1][2]);
        assertEquals(2, g.pieces);
    }

    @Test
    public void twoOfAKindDoNotBreak() {
        Game g = game(DIRT, DIRT);
        g.hardDrop();
        assertFalse(g.clearing);
        assertEquals(DIRT, g.grid[ROWS - 1][3]);
        assertEquals(DIRT, g.grid[ROWS - 2][3]);
        assertEquals(0, g.score);
    }

    @Test
    public void halvesOfASidewaysPairFallSeparately() {
        Game g = game(DIRT, LEAF);
        g.grid[ROWS - 1][3] = SAND;
        g.grid[ROWS - 2][3] = ICE;
        g.rotate(); // leaf now to the right, over the empty column 4
        assertEquals(4, g.sx());
        int[] land = g.landing();
        assertEquals(ROWS - 3, land[1]);
        assertEquals(ROWS - 1, land[3]);
        g.hardDrop();
        assertEquals(DIRT, g.grid[ROWS - 3][3]);
        assertEquals(LEAF, g.grid[ROWS - 1][4]);
    }

    @Test
    public void stoneCracksThenBreaksAndGoldIsCollected() {
        Game g = game(DIRT, LEAF);
        g.grid[ROWS - 1][0] = DIRT;
        g.grid[ROWS - 1][1] = DIRT;
        g.grid[ROWS - 1][3] = STONE; // right of where the third dirt lands
        g.grid[ROWS - 2][0] = GOLD;  // on top of a dirt
        g.move(-1);
        g.hardDrop();
        finish(g);
        // The stone next to the break cracked; the gold next to it was collected.
        assertEquals(CRACKED, g.grid[ROWS - 1][3]);
        assertEquals(EMPTY, g.grid[ROWS - 1][0]);
        assertEquals(30 + 100, g.score);

        // Break something next to the cracked stone: it goes.
        g.grid[ROWS - 1][4] = SAND;
        g.grid[ROWS - 1][5] = SAND;
        g.kindA = SAND;
        g.kindB = BRICK;
        g.px = 6;
        g.hardDrop();
        finish(g);
        assertEquals(EMPTY, g.grid[ROWS - 1][3]);
        assertEquals(130 + 30 + 20, g.score);
    }

    @Test
    public void bombBlowsUpEverythingAroundItIncludingStone() {
        Game g = game(BOMB, LEAF);
        g.grid[ROWS - 1][2] = STONE;
        g.grid[ROWS - 1][3] = STONE;
        g.grid[ROWS - 1][4] = BRICK;
        g.grid[ROWS - 1][6] = BRICK; // out of reach
        g.hardDrop(); // bomb rests at row ROWS-2, leaf on top of it
        assertTrue(g.clearing);
        finish(g);
        for (int x = 2; x <= 4; x++)
            for (int y = ROWS - 3; y < ROWS; y++) assertEquals(EMPTY, g.grid[y][x]);
        assertEquals(BRICK, g.grid[ROWS - 1][6]);
        assertEquals(50, g.score); // bomb + leaf + two stones + brick
    }

    @Test
    public void secondBreakInAChainScoresDouble() {
        Game g = game(DIRT, DIRT);
        // Column 1 from the floor up: leaf, dirt, leaf. Column 2: leaf.
        // Dirt+dirt dropped into column 0 joins the dirt in column 1. When those three break,
        // the top leaf falls onto the bottom leaf, next to the leaf in column 2: a second break.
        g.grid[ROWS - 1][1] = LEAF;
        g.grid[ROWS - 2][1] = DIRT;
        g.grid[ROWS - 3][1] = LEAF;
        g.grid[ROWS - 1][2] = LEAF;
        g.px = 0;
        g.hardDrop();
        assertEquals(1, g.chain);
        g.finishClear();
        assertTrue(g.clearing);
        assertEquals(2, g.chain);
        g.finishClear();
        assertFalse(g.clearing);
        assertEquals(30 + 30 * 2, g.score);
    }

    @Test
    public void rotationNudgesOffTheWallAndSwapsInANarrowGap() {
        Game g = game(DIRT, LEAF);
        while (g.move(1)) { /* to the right wall */ }
        assertEquals(COLS - 1, g.px);
        assertTrue(g.rotate()); // leaf wants to go right of the wall: pair shifts left
        assertEquals(COLS - 2, g.px);
        assertEquals(COLS - 1, g.sx());

        Game n = game(DIRT, LEAF);
        for (int y = 0; y < ROWS; y++) {
            n.grid[y][2] = STONE;
            n.grid[y][4] = STONE;
        }
        assertTrue(n.rotate()); // no room sideways: the two swap
        assertEquals(n.px, n.sx());
        assertEquals(n.py + 1, n.sy());
    }

    @Test
    public void gameEndsWhenTheSpawnSpotIsBlocked() {
        Game g = game(DIRT, LEAF);
        for (int y = 2; y < ROWS; y++) g.grid[y][3] = y % 2 == 0 ? STONE : GOLD;
        g.hardDrop();
        assertTrue(g.over);
        assertFalse(g.move(1));
        assertFalse(g.rotate());
    }

    @Test
    public void randomPlayNeverBreaksTheBoard() {
        Random r = new Random(42);
        for (int n = 0; n < 300; n++) {
            Game g = new Game(n);
            for (int steps = 0; !g.over && steps < 200000; steps++) {
                if (g.clearing) {
                    g.finishClear();
                } else {
                    switch (r.nextInt(5)) {
                        case 0: g.move(-1); break;
                        case 1: g.move(1); break;
                        case 2: g.rotate(); break;
                        case 3: g.stepDown(); break;
                        default: g.hardDrop();
                    }
                }
                if (!g.clearing) {
                    // Nothing floats and nothing is left marked.
                    for (int x = 0; x < COLS; x++) {
                        boolean solid = false;
                        for (int y = 0; y < ROWS; y++) {
                            assertFalse(g.marked[y][x]);
                            if (g.grid[y][x] != EMPTY) solid = true;
                            else assertFalse("gap under a block", solid);
                        }
                    }
                    if (!g.over) {
                        assertEquals(EMPTY, g.grid[g.py][g.px]);
                        assertEquals(EMPTY, g.grid[g.sy()][g.sx()]);
                    }
                }
            }
            assertTrue("game should end", g.over);
        }
    }

    @Test
    public void aSavedGameComesBackTheSame() {
        Game g = new Game(3);
        for (int i = 0; i < 40 && !g.over; i++) {
            g.move(i % 3 - 1);
            if (i % 2 == 0) g.rotate();
            g.hardDrop();
            finish(g);
        }
        assertFalse(g.over);
        g.stepDown();
        Game back = Game.restore(g.save(), 99);
        assertTrue(back != null);
        assertEquals(g.save(), back.save());
        assertEquals(g.score, back.score);
        assertFalse(back.over || back.clearing);
    }

    @Test
    public void brokenSavesAreRejected() {
        String good = new Game(3).save();
        assertTrue(Game.restore(null, 1) == null);
        assertTrue(Game.restore("", 1) == null);
        assertTrue(Game.restore(good + "0,", 1) == null);
        assertTrue(Game.restore(good.replaceFirst("^0,", "x,"), 1) == null);
        // A block where the falling pair should be.
        String[] parts = good.split(",");
        parts[11 + 1 * COLS + 3] = "1";
        assertTrue(Game.restore(String.join(",", parts) + ",", 1) == null);
    }

    @Test
    public void soundsAreShortAndNotSilent() {
        for (int id = 0; id < Tones.COUNT; id++) {
            short[] s = Tones.make(id);
            assertTrue(s.length > 100 && s.length < Tones.RATE);
            int peak = 0;
            for (short v : s) peak = Math.max(peak, Math.abs(v));
            assertTrue(peak > 3000);
        }
    }
}
