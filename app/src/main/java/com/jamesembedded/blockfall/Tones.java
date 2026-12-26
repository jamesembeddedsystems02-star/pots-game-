package com.jamesembedded.blockfall;

import java.util.Random;

/** The sound effects, made in code as short retro beeps. No Android imports and no audio files. */
public final class Tones {
    public static final int RATE = 22050;
    public static final int MOVE = 0, TURN = 1, LAND = 2, BOMB = 3, OVER = 4, CLEAR = 5, CLEAR_STEPS = 5,
            COUNT = CLEAR + CLEAR_STEPS;

    private Tones() {}

    /** 16-bit mono samples for one sound. CLEAR + n is the break sound for chain step n + 1, each higher. */
    public static short[] make(int id) {
        switch (id) {
            case MOVE: return tone(520, 520, 25, 0.25, 0);
            case TURN: return tone(660, 880, 45, 0.3, 0);
            case LAND: return tone(180, 90, 70, 0.5, 0);
            case BOMB: return tone(120, 40, 280, 0.7, 0.8);
            case OVER: return tone(440, 110, 600, 0.5, 0);
            default:
                double f = 523.25 * Math.pow(2, (id - CLEAR) * 2 / 12.0);
                return tone(f, f * 1.5, 150, 0.5, 0);
        }
    }

    /** A beep sliding from f0 to f1 Hz that fades out, optionally mixed with noise. */
    private static short[] tone(double f0, double f1, int ms, double volume, double noise) {
        int n = RATE * ms / 1000;
        short[] out = new short[n];
        Random r = new Random(7);
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            phase += 2 * Math.PI * (f0 + (f1 - f0) * t) / RATE;
            double s = Math.sin(phase);
            double wave = 0.5 * s + 0.5 * Math.signum(s); // half sine, half square: soft but retro
            wave = wave * (1 - noise) + (r.nextDouble() * 2 - 1) * noise;
            double fade = Math.min(1, i / (RATE * 0.002)) * Math.exp(-4 * t);
            out[i] = (short) (wave * fade * volume * 32767);
        }
        return out;
    }
}
