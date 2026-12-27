package android.os;
/** Time that a test can let pass: sleeping takes 3 real ms and moves the clock on by what was asked. */
public final class SystemClock {
    public static final java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(100_000);
    public static volatile boolean real; // the session's sleep takes its real time
    public static long elapsedRealtime() { return now.get(); }
    public static long uptimeMillis() { return now.get(); }
    public static void sleep(long ms) { try { Thread.sleep(real ? ms : 3); } catch (InterruptedException e) { } if (Thread.currentThread().getName().equals("wifi-room")) now.addAndGet(ms); }
}
