package dev.ctrnf.testapp;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** Short sounds of the start screen, made here: a tick when a controller moves, a chirp for a choice, a lower one for
 *  going back. They are the phone's "system sounds": silent with the ringer off. Settings turns them off (app.properties, menu_sounds). */
final class MenuSound {
    static final int MOVE = 0, CHOOSE = 1, BACK = 2, RATE = 22050;
    static final String KEY = "menu_sounds";
    private final AudioTrack[] tracks = new AudioTrack[3];
    boolean on = true;

    /** One sound: a tone that slides from one pitch to another and dies away. */
    static short[] tone(int kind) {
        double from = kind == MOVE ? 880 : kind == CHOOSE ? 620 : 540, to = kind == MOVE ? 940 : kind == CHOOSE ? 1240 : 310, sec = kind == MOVE ? .035 : .11, loud = kind == MOVE ? .10 : .16, at = 0;
        short[] s = new short[(int) (RATE * sec)];
        for (int i = 0; i < s.length; ++i) {
            double t = i / (double) s.length, rise = Math.min(1, i / (RATE * .003)), fall = (1 - t) * (1 - t);
            at += 2 * Math.PI * (from + (to - from) * t) / RATE;
            s[i] = (short) (32767 * loud * rise * fall * (Math.sin(at) + .3 * Math.sin(2 * at)) / 1.3);
        }
        return s;
    }
    void play(int kind) {
        if (!on) return;
        try {
            AudioTrack t = tracks[kind];
            if (t == null) {
                short[] s = tone(kind);
                t = new AudioTrack.Builder().setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.length * 2)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).build();
                t.write(s, 0, s.length);
                tracks[kind] = t;
            } else { t.stop(); t.reloadStaticData(); }
            t.play();
        } catch (RuntimeException e) { on = false; } // a phone without a free track: no sounds, nothing else changes
    }
    void close() { for (int i = 0; i < tracks.length; ++i) if (tracks[i] != null) { tracks[i].release(); tracks[i] = null; } }
}
