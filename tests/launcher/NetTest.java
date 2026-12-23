package dev.ctrnf.testapp;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Tries again where GitHub was not reached, and what the player is told (Net.java). Run: tests/launcher/run.sh */
public class NetTest {
    static int failed, passed, runs;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    /** Fails with e this many times, then answers. */
    static String run(int times, int failures, Exception e, AtomicBoolean cancel) {
        runs = 0;
        try { return Net.tries(times, 1, cancel, () -> { if (++runs <= failures) throw e; return "ok"; }); } catch (Exception x) { return x == e ? "failed" : "other " + x; }
    }
    public static void main(String[] args) {
        L.useForTest("en", null);
        SocketTimeoutException slow = new SocketTimeoutException("failed to connect to github.com/192.0.2.1 (port 443) from /192.0.2.2 (port 40000) after 8000ms");
        check(run(3, 0, slow, null).equals("ok") && runs == 1, "an answer: once");
        check(run(3, 2, slow, null).equals("ok") && runs == 3, "reached at the third try");
        check(run(3, 9, slow, new AtomicBoolean()).equals("failed") && runs == 3, "no more than three");
        check(run(2, 1, new ConnectException("refused"), null).equals("ok") && run(2, 1, new UnknownHostException("github.com"), null).equals("ok") && run(2, 1, new java.net.NoRouteToHostException("x"), null).equals("ok")
            && run(2, 1, new javax.net.ssl.SSLHandshakeException("reset"), null).equals("ok"), "every way of not reaching it");
        check(run(3, 1, new IOException("HTTP 404"), null).equals("failed") && runs == 1, "an answer that is wrong is not asked for again");
        check(run(3, 1, new InterruptedException(), null).equals("failed") && runs == 1, "nor a cancelled one");
        check(run(3, 1, slow, new AtomicBoolean(true)).equals("failed") && runs == 1, "nothing after a cancel");
        String s = Net.plain(slow).getMessage();
        check(s.equals("Could not reach GitHub. Try again or change the network."), "the player reads: " + s);
        IOException other = new IOException("HTTP 500");
        check(Net.plain(other) == other && Net.plain(slow) instanceof IOException, "other errors keep their words");
        System.out.println("NetTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
