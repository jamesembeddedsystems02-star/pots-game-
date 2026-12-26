package com.jamesembedded.blockfall;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

/** Draws the game and turns touches into moves. All rules live in {@link Game}. */
public final class GameView extends View {
    private static final int CLEAR_MS = 220, RESTART_DELAY_MS = 600, POPUP_MS = 700;
    private static final String[] MENU = {"RESUME", "SOUND", "NEW GAME"};
    private static final int BG = 0xFF14161C, WELL = 0xFF1E222B, WELL_ALT = 0xFF232833,
            INK = 0xFFF2F2F2, DIM = 0xFF8B93A3, GOLD_INK = 0xFFFFCB3D;

    private final Bitmap[] tiles = new Bitmap[Game.KINDS];
    private final Paint pixel = new Paint(); // unfiltered, so the pixel art stays crisp when scaled up
    private final Paint fill = new Paint();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final SharedPreferences prefs;
    private final Sfx sfx = new Sfx();

    private Game game;
    private int best, bestAtStart, lastChain, lastPieces, popupChain;
    private int insetL, insetT, insetR, insetB;
    private float cell, boardX, boardY, hudY, hudH;
    private long lastFrame, fallAcc, clearAcc, overAt, popupUntil;
    private boolean paused;

    private float anchorX, anchorY, downY;
    private long downTime;
    private boolean dragged, gestureDone;

    public GameView(Context context) {
        super(context);
        for (int k = 1; k < Game.KINDS; k++)
            tiles[k] = Bitmap.createBitmap(Textures.make(k), Textures.N, Textures.N, Bitmap.Config.ARGB_8888);
        pixel.setFilterBitmap(false);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0x66FFFFFF);
        text.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        prefs = context.getSharedPreferences("blockfall", Context.MODE_PRIVATE);
        best = prefs.getInt("best", 0);
        sfx.on = prefs.getBoolean("sound", true);
        Game saved = Game.restore(prefs.getString("game", null), System.nanoTime());
        start(saved != null ? saved : new Game(System.nanoTime()));
        paused = saved != null; // a game from last time waits for RESUME
    }

    /** The app is going to the background: pause, and keep the game for next time. */
    public void leave() {
        while (game.clearing) game.finishClear();
        sync();
        if (game.over) {
            prefs.edit().remove("game").apply();
        } else {
            paused = true;
            prefs.edit().putString("game", game.save()).apply();
        }
        invalidate();
    }

    public void release() {
        sfx.release();
    }

    private void start(Game g) {
        game = g;
        bestAtStart = best;
        fallAcc = clearAcc = overAt = popupUntil = 0;
        lastChain = 0;
        lastPieces = g.pieces;
        paused = false;
        lastFrame = SystemClock.uptimeMillis();
        invalidate();
    }

    // ---- layout -------------------------------------------------------------------------

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        // On Android 15+ the app draws behind the status and navigation bars; keep the game clear of them.
        if (Build.VERSION.SDK_INT >= 30) {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            insetL = i.left;
            insetT = i.top;
            insetR = i.right;
            insetB = i.bottom;
        } else {
            insetL = insets.getSystemWindowInsetLeft();
            insetT = insets.getSystemWindowInsetTop();
            insetR = insets.getSystemWindowInsetRight();
            insetB = insets.getSystemWindowInsetBottom();
        }
        place();
        return insets;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        place();
    }

    private void place() {
        float w = getWidth() - insetL - insetR, h = getHeight() - insetT - insetB;
        if (w <= 0 || h <= 0) return;
        hudH = h * 0.12f;
        float gap = h * 0.015f;
        cell = (float) Math.floor(Math.min(w * 0.94f / Game.COLS, (h - hudH - 2 * gap) / Game.ROWS));
        boardX = insetL + (w - cell * Game.COLS) / 2f;
        float used = hudH + gap + cell * Game.ROWS;
        hudY = insetT + (h - used) / 2f;
        boardY = hudY + hudH + gap;
        line.setStrokeWidth(Math.max(2f, cell * 0.06f));
        invalidate();
    }

    // ---- frame --------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        long dt = Math.min(50, now - lastFrame);
        lastFrame = now;
        if (!paused) update(dt);

        c.drawColor(BG);
        if (cell <= 0) return;
        drawBoard(c);
        drawHud(c);
        if (game.over) drawGameOver(c);
        else if (paused) drawMenu(c);
        else if (now < popupUntil) drawPopup(c);
        else if (game.pieces <= 2) drawHint(c);

        if (!paused && !game.over) postInvalidateOnAnimation();
    }

    private void update(long dt) {
        if (game.over) return;
        if (game.clearing) {
            clearAcc += dt;
            if (clearAcc >= CLEAR_MS) {
                clearAcc = 0;
                game.finishClear();
                sync();
            }
            return;
        }
        fallAcc += dt;
        if (fallAcc >= game.fallMs()) {
            fallAcc = 0;
            game.stepDown();
            sync();
        }
    }

    /** Call after anything that may have changed the game: sounds, buzz, pop-up, best score. */
    private void sync() {
        if (game.clearing && game.chain != lastChain) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            sfx.play(game.bombBreaking() ? Tones.BOMB
                    : Tones.CLEAR + Math.min(game.chain, Tones.CLEAR_STEPS) - 1);
            if (game.chain >= 2) {
                popupChain = game.chain;
                popupUntil = SystemClock.uptimeMillis() + POPUP_MS;
            }
        } else if (game.over && overAt == 0) {
            sfx.play(Tones.OVER);
        } else if (game.pieces != lastPieces && lastChain == 0) {
            sfx.play(Tones.LAND); // a pair landed and nothing broke
        }
        lastPieces = game.pieces;
        lastChain = game.clearing ? game.chain : 0;
        if (game.score > best) {
            best = game.score;
            prefs.edit().putInt("best", best).apply();
        }
        if (game.over && overAt == 0) {
            overAt = SystemClock.uptimeMillis();
            prefs.edit().remove("game").apply(); // a finished game must not come back on the next launch
        }
        invalidate();
    }

    // ---- drawing ------------------------------------------------------------------------

    private void drawBoard(Canvas c) {
        float w = cell * Game.COLS, h = cell * Game.ROWS;
        fill.setColor(WELL);
        c.drawRect(boardX, boardY, boardX + w, boardY + h, fill);
        fill.setColor(WELL_ALT);
        for (int x = 1; x < Game.COLS; x += 2) c.drawRect(cx(x), boardY, cx(x + 1), boardY + h, fill);

        float p = clearAcc / (float) CLEAR_MS;
        for (int y = 0; y < Game.ROWS; y++) {
            for (int x = 0; x < Game.COLS; x++) {
                int k = game.grid[y][x];
                if (k == Game.EMPTY) continue;
                if (!game.marked[y][x]) {
                    tile(c, k, cx(x), cy(y), cell);
                    continue;
                }
                // Breaking: shrink and flash white.
                float in = cell * 0.35f * p;
                tile(c, k, cx(x) + in, cy(y) + in, cell - 2 * in);
                fill.setColor(((int) (200 * (1 - p)) << 24) | 0xFFFFFF);
                c.drawRect(box, fill);
            }
        }

        if (game.over || game.clearing) return;
        int[] land = game.landing();
        float half = line.getStrokeWidth() / 2f;
        for (int i = 0; i < 4; i += 2) {
            box.set(cx(land[i]) + half, cy(land[i + 1]) + half, cx(land[i] + 1) - half, cy(land[i + 1] + 1) - half);
            c.drawRect(box, line);
        }
        tile(c, game.kindA, cx(game.px), cy(game.py), cell);
        tile(c, game.kindB, cx(game.sx()), cy(game.sy()), cell);
    }

    private void drawHud(Canvas c) {
        float col = cell * Game.COLS / 4f;
        float labelSize = hudH * 0.19f, valueSize = Math.min(hudH * 0.34f, col / 4.3f);
        float labelY = hudY + hudH * 0.30f, valueY = hudY + hudH * 0.80f;
        text.setTextAlign(Paint.Align.LEFT);
        String[] labels = {"SCORE", "BEST", "LEVEL", "NEXT"};
        int[] values = {game.score, best, game.level};
        for (int i = 0; i < 4; i++) {
            say(c, labels[i], boardX + i * col, labelY, labelSize, DIM);
            if (i < 3) say(c, Integer.toString(values[i]), boardX + i * col, valueY, valueSize, INK);
        }
        float t = hudH * 0.38f, nx = boardX + 3 * col, ny = valueY - t * 0.9f;
        tile(c, game.nextA, nx, ny, t);
        tile(c, game.nextB, nx + t * 1.1f, ny, t);

        // Pause sign in the corner. Tapping anywhere on this top strip pauses.
        float bar = labelSize * 0.28f, right = boardX + 4 * col, top = labelY - labelSize * 0.75f;
        fill.setColor(DIM);
        c.drawRect(right - bar * 3, top, right - bar * 2, labelY, fill);
        c.drawRect(right - bar, top, right, labelY, fill);
    }

    private void drawPopup(Canvas c) {
        text.setTextAlign(Paint.Align.CENTER);
        say(c, "CHAIN x" + popupChain, boardX + cell * Game.COLS / 2f, boardY + cell * 3f, cell * 0.75f, GOLD_INK);
    }

    private void drawMenu(Canvas c) {
        float w = cell * Game.COLS, mid = boardX + w / 2f;
        fill.setColor(0xC8000000);
        c.drawRect(boardX, boardY, boardX + w, boardY + cell * Game.ROWS, fill);
        text.setTextAlign(Paint.Align.CENTER);
        say(c, "PAUSED", mid, boardY + cell * 3f, cell * 0.8f, INK);
        for (int i = 0; i < MENU.length; i++) {
            float top = menuTop(i);
            fill.setColor(WELL_ALT);
            c.drawRect(boardX + cell, top, boardX + w - cell, top + cell * 1.1f, fill);
            String label = i == 1 ? (sfx.on ? "SOUND ON" : "SOUND OFF") : MENU[i];
            say(c, label, mid, top + cell * 0.72f, cell * 0.45f, i == 0 ? GOLD_INK : INK);
        }
    }

    private float menuTop(int i) {
        return boardY + cell * (4.4f + i * 1.5f);
    }

    /** Which menu button is at this point, or -1. */
    private int menuAt(float x, float y) {
        if (x < boardX + cell || x > boardX + cell * (Game.COLS - 1)) return -1;
        for (int i = 0; i < MENU.length; i++) if (y >= menuTop(i) && y <= menuTop(i) + cell * 1.1f) return i;
        return -1;
    }

    private void drawHint(Canvas c) {
        float size = cell * 0.36f, mid = boardX + cell * Game.COLS / 2f, y = boardY + cell * (Game.ROWS - 4.2f);
        text.setTextAlign(Paint.Align.CENTER);
        say(c, "DRAG to move", mid, y, size, 0xAAFFFFFF);
        say(c, "TAP to turn", mid, y + size * 1.6f, size, 0xAAFFFFFF);
        say(c, "SWIPE DOWN to drop", mid, y + size * 3.2f, size, 0xAAFFFFFF);
    }

    private void drawGameOver(Canvas c) {
        float w = cell * Game.COLS, mid = boardX + w / 2f, y = boardY + cell * Game.ROWS * 0.40f;
        fill.setColor(0xC8000000);
        c.drawRect(boardX, boardY, boardX + w, boardY + cell * Game.ROWS, fill);
        text.setTextAlign(Paint.Align.CENTER);
        say(c, "GAME OVER", mid, y, cell * 0.8f, INK);
        boolean record = game.score > bestAtStart;
        say(c, (record ? "NEW BEST " : "SCORE ") + game.score, mid, y + cell * 1.1f, cell * 0.5f, record ? GOLD_INK : INK);
        say(c, "Tap to play again", mid, y + cell * 2.3f, cell * 0.4f, DIM);
    }

    private void tile(Canvas c, int kind, float x, float y, float size) {
        box.set(x, y, x + size, y + size);
        c.drawBitmap(tiles[kind], null, box, pixel);
    }

    private void say(Canvas c, String s, float x, float y, float size, int color) {
        text.setTextSize(size);
        text.setColor(color);
        c.drawText(s, x, y, text);
    }

    private float cx(int col) { return boardX + col * cell; }
    private float cy(int row) { return boardY + row * cell; }

    // ---- touch --------------------------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float step = cell * 0.8f;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                gestureDone = false;
                if (game.over) {
                    // A short wait, so a tap meant for the last move does not restart by accident.
                    if (SystemClock.uptimeMillis() - overAt > RESTART_DELAY_MS) start(new Game(System.nanoTime()));
                    gestureDone = true;
                    return true;
                }
                if (paused) {
                    int button = menuAt(e.getX(), e.getY());
                    if (button == 0) {
                        paused = false;
                        lastFrame = SystemClock.uptimeMillis();
                    } else if (button == 1) {
                        sfx.on = !sfx.on;
                        prefs.edit().putBoolean("sound", sfx.on).apply();
                        sfx.play(Tones.TURN);
                    } else if (button == 2) {
                        start(new Game(System.nanoTime()));
                    }
                    gestureDone = true;
                    invalidate();
                    return true;
                }
                if (e.getY() < boardY) { // the top strip
                    paused = true;
                    gestureDone = true;
                    invalidate();
                    return true;
                }
                anchorX = e.getX();
                anchorY = downY = e.getY();
                downTime = e.getEventTime();
                dragged = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                if (gestureDone || step <= 0) return true;
                while (Math.abs(e.getX() - anchorX) >= step) {
                    int dir = e.getX() > anchorX ? 1 : -1;
                    if (game.move(dir)) sfx.play(Tones.MOVE);
                    anchorX += dir * step;
                    dragged = true;
                }
                while (!gestureDone && e.getY() - anchorY >= step) {
                    anchorY += step;
                    dragged = true;
                    fallAcc = 0;
                    if (!game.stepDown()) gestureDone = true; // landed: the rest of this drag is not for the next pair
                }
                sync();
                return true;

            case MotionEvent.ACTION_UP:
                if (gestureDone) return true;
                long held = e.getEventTime() - downTime;
                if (!dragged && held < 300) {
                    if (game.rotate()) sfx.play(Tones.TURN);
                }
                else if (e.getY() - downY > cell * 2.5f && held < 250) game.hardDrop();
                sync();
                return true;

            default:
                return true;
        }
    }
}
