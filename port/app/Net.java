package dev.ctrnf.testapp;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Reaching GitHub over a phone's network: one more try where the server was not reached at all, and a sentence for the player in
 *  place of the system's own ("failed to connect to ... after 8000ms"). Plain Java (tests/launcher/NetTest.java). */
final class Net {
    private Net() { }
    interface Call<T> { T run() throws Exception; }

    /** The server was not reached, as opposed to an answer that was not the wanted one. */
    static boolean unreachable(Throwable e) {
        return e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException || e instanceof java.net.ConnectException
            || e instanceof java.net.NoRouteToHostException || e instanceof javax.net.ssl.SSLException;
    }
    /** Up to `times` tries; only an unreachable server is tried again, and nothing after a cancel (cancel may be null). */
    static <T> T tries(int times, long pauseMs, AtomicBoolean cancel, Call<T> c) throws Exception {
        for (int i = 1; ; ++i) try { return c.run(); } catch (IOException e) {
            if (i >= times || !unreachable(e) || cancel != null && cancel.get()) throw e;
            try { Thread.sleep(pauseMs); } catch (InterruptedException x) { Thread.currentThread().interrupt(); throw e; }
        }
    }
    /** For the player; anything else passes unchanged. */
    static Exception plain(Exception e) {
        return unreachable(e) ? new IOException(L.t("تعذر الوصول إلى GitHub. جرّب مرة أخرى أو غيّر الشبكة.", "Could not reach GitHub. Try again or change the network.")) : e;
    }
}
