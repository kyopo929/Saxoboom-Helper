package com.kyopo929.saxoboom;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** A short bluesy lick, worked out in code (no sound files). Plays only when you ask for a solo. */
final class Solo {
    static final int RATE = 22050;
    private static final float[][] NOTES = { {220, .2f}, {261.6f, .2f}, {293.7f, .2f}, {311.1f, .15f}, {329.6f, .45f}, {392, .2f}, {329.6f, .2f}, {293.7f, .2f}, {261.6f, .2f}, {293.7f, .2f}, {220, .9f} };
    private static short[] pcm;
    private AudioTrack track;

    static synchronized short[] sound() {
        if (pcm != null) return pcm;
        float total = 0;
        for (float[] n : NOTES) total += n[1];
        short[] out = new short[(int) (total * RATE) + 1];
        int at = 0;
        double phase = 0, low = 0, low2 = 0;
        for (float[] n : NOTES) {
            int len = (int) (n[1] * RATE);
            for (int i = 0; i < len && at < out.length; i++, at++) {
                double t = i / (double) RATE, bend = t < .05 ? .95 + t : 1, vib = 1 + .008 * Math.sin(2 * Math.PI * 5.5 * t) * Math.min(1, t * 4);
                phase = (phase + n[0] * bend * vib / RATE) % 1;
                double saw = 2 * phase - 1;
                low += .32 * (saw - low);
                low2 += .32 * (low - low2);
                double env = Math.min(1, Math.min(t / .025, (n[1] - t) / .05));
                out[at] = (short) (low2 * env * 9000);
            }
        }
        return pcm = out;
    }
    void play() {
        stop();
        try {
            short[] s = sound();
            track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.length * 2).build();
            track.write(s, 0, s.length);
            track.play();
        } catch (RuntimeException e) { stop(); } // no sound, still a dance
    }
    void stop() {
        if (track != null) try { track.release(); } catch (RuntimeException e) { /* already gone */ }
        track = null;
    }
}
