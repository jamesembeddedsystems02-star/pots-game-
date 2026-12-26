package com.jamesembedded.blockfall;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** Plays the sounds from {@link Tones}. If audio fails for any reason the game just stays silent. */
final class Sfx {
    private final AudioTrack[] tracks = new AudioTrack[Tones.COUNT];
    boolean on = true;

    Sfx() {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(Tones.RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build();
        for (int id = 0; id < Tones.COUNT; id++) {
            try {
                short[] samples = Tones.make(id);
                AudioTrack t = new AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(samples.length * 2)
                        .build();
                t.write(samples, 0, samples.length);
                tracks[id] = t;
            } catch (RuntimeException e) {
                tracks[id] = null;
            }
        }
    }

    void play(int id) {
        AudioTrack t = tracks[id];
        if (!on || t == null) return;
        try {
            t.stop();
            t.reloadStaticData();
            t.play();
        } catch (IllegalStateException e) {
            // Leave it silent.
        }
    }

    void release() {
        for (int i = 0; i < tracks.length; i++) {
            if (tracks[i] != null) tracks[i].release();
            tracks[i] = null;
        }
    }
}
