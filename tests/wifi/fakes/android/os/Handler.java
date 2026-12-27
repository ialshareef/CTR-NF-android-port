package android.os;
public class Handler { public Handler(Looper l) { } public final boolean post(Runnable r) { synchronized (Handler.class) { r.run(); } return true; } }
