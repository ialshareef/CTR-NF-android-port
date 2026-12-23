package android.os;
/** The main thread's work waits in View.later until the test runs it: so what comes late can be tried late. */
public class Handler { public final boolean post(Runnable r) { android.view.View.later.add(r); return true; } }
