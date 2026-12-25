package dev.ctrnf.testapp;

/** The presenter's measurements (present/probe.c, in libbbpresent.so): real times on the screen, and small copies of the
 *  pictures for the flash detector. Nothing of it runs until on() asks for it. */
final class PresentProbe {
    static final int TIMES = 1, PICTURES = 2, W = 96, H = 54;
    static { System.loadLibrary("bbpresent"); }
    static native void on(int parts);
    /** {frame, came from the game, taken by the system, on the screen (0: not known)} of each frame since the last call, in ns
     *  of System.nanoTime(); returns how many frames. */
    static native int times(long[] out);
    /** The next picture (W x H, RGBA) and {frame, came from the game, cost of the copy in ns, copied, missed}; 1: there it is, 0: none within ms, -1: off. */
    static native int picture(byte[] px, long[] meta, int ms);
    private PresentProbe() { }
}
