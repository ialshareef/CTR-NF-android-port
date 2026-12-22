package dev.ctrnf.testapp;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.system.Os;
import android.system.OsConstants;
import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;
import java.util.function.Consumer;

/** Plays what the loader writes into its sound pipe (BB_AUDIO_FIFO: signed 16-bit stereo, 48 kHz). The pipe is small
 *  and playing it is the loader's sound clock. After the idea of BBA 1.2.0's AudioBridge. */
final class Sound {
    private static final int RATE = 48000, FRAME = 4, F_SETPIPE_SZ = 1031;
    private final File fifo;
    private final Consumer<String> log;
    private volatile AudioTrack track;
    private volatile boolean running = true;
    private boolean paused;
    private float volume = 1f; // of this start of the game: 0 to 1, over the phone's own volume
    synchronized float volume() { return volume; }
    synchronized void volume(float v) {
        volume = Math.max(0f, Math.min(1f, v));
        if (track != null) track.setVolume(volume);
    }

    Sound(File fifo, Consumer<String> log) throws Exception {
        this.fifo = fifo;
        this.log = log;
        if (fifo.exists()) fifo.delete(); // a pipe of an earlier run, perhaps with old samples
        Os.mkfifo(fifo.getPath(), OsConstants.S_IRUSR | OsConstants.S_IWUSR);
        // Read-write: neither side waits for the other to open, and there is no end of file between two programs.
        RandomAccessFile pipe = new RandomAccessFile(fifo, "rw");
        try { Os.fcntlInt(pipe.getFD(), F_SETPIPE_SZ, 8192); } catch (Exception ignored) { } // 43 ms; the default is 340
        Thread t = new Thread(() -> run(pipe), "sound");
        t.setPriority(Thread.MAX_PRIORITY);
        t.start();
    }

    synchronized void pause(boolean on) {
        paused = on;
        AudioTrack t = track;
        if (t == null) return;
        if (on) t.pause(); else t.play();
        notifyAll();
    }

    synchronized void stop() {
        running = false;
        notifyAll();
        // The reader may be waiting on the empty pipe: a frame of silence lets it look at `running`.
        try (RandomAccessFile wake = new RandomAccessFile(fifo, "rw")) { wake.write(new byte[FRAME]); } catch (Exception ignored) { }
    }

    private void run(RandomAccessFile pipe) {
        try (pipe; FileInputStream in = new FileInputStream(pipe.getFD())) {
            int least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(least, RATE * FRAME / 20)).setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build();
            synchronized (this) { track = t; t.setVolume(volume); if (!paused) t.play(); }
            byte[] buffer = new byte[4096];
            int held = 0, loudest = 0, crossings = 0, last = 0, underruns = 0;
            long frames = 0, silent = 0, counted = 0;
            while (running) {
                int n = in.read(buffer, held, buffer.length - held);
                if (n <= 0) { Thread.sleep(5); continue; }
                int whole = (held + n) / FRAME * FRAME;
                for (int i = 0; i < whole; i += FRAME) {
                    int v = (short) (buffer[i] & 255 | buffer[i + 1] << 8);
                    loudest = Math.max(loudest, Math.abs(v));
                    if (v == 0) ++silent;
                    if (last < 0 && v >= 0) ++crossings;
                    last = v;
                }
                for (int at = 0; at < whole && running; ) { // a paused track takes nothing: wait until it plays
                    int w = t.write(buffer, at, whole - at);
                    if (w < 0) throw new IllegalStateException("AudioTrack.write: " + w);
                    at += w;
                    synchronized (this) { while (paused && running) wait(); }
                }
                frames += whole / FRAME;
                counted += whole / FRAME;
                held += n - whole;
                if (held > 0) System.arraycopy(buffer, whole, buffer, 0, held);
                if (counted >= 5 * RATE) {
                    int now = t.getUnderrunCount();
                    log.accept("S| " + frames / RATE + " s written, " + (t.getPlaybackHeadPosition() & 0xffffffffL) / RATE + " s played; last 5 s: loudest " + loudest
                        + ", " + crossings * (long) RATE / counted + " Hz, " + silent + " silent samples, " + (now - underruns) + " underruns");
                    underruns = now; loudest = crossings = 0; silent = counted = 0;
                }
            }
            synchronized (this) { track = null; }
            t.release();
        } catch (Exception e) {
            log.accept("S| sound stopped: " + e);
        }
        fifo.delete();
    }
}
