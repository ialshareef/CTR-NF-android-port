package dev.ctrnf.testapp;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** The files fetched when online play is turned on (OnlineParts.java), against a small server on this computer standing for
 *  GitHub. Run: tests/launcher/run.sh */
public class OnlinePartsTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static String bad(String... lines) { try { new OnlineParts(Arrays.asList(lines)); return null; } catch (IOException e) { return e.getMessage(); } }
    static String fetch(OnlineParts p, File dir, DriverSources.Web web, AtomicBoolean cancel) {
        try { p.fetch(dir, web, (d, t) -> { }, cancel); return null; } catch (IOException e) { return String.valueOf(e.getMessage()); }
    }
    static boolean clean(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) if (f.isDirectory() ? !clean(f) : f.getName().endsWith(".part")) return false; return true; }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        String at = "https://raw.githubusercontent.com/Someone/Some-Repo/0123456789abcdef0123456789abcdef01234567/", none = new String(new char[64]).replace('\0', 'a');
        String head = "# " + at, good = none + " 5 a/b.igz";
        check(bad(head, good) == null, "a good list");
        for (String[] l : new String[][] {{}, {head}, {good}, {"# https://example.com/a/b/0123456789abcdef0123456789abcdef01234567/", good}, {head.replace("https", "http"), good},
                {"# https://raw.githubusercontent.com/Someone/Some-Repo/main/", good}, {head, none + " 5 ../b.igz"}, {head, none + " 5 a/../b"}, {head, none + " 5 /a/b"}, {head, none + " 5 a//b"},
                {head, none + " 0 a/b"}, {head, none + " 99999999 a/b"}, {head, none + " -1 a/b"}, {head, "abc 5 a/b"}, {head, none + " 5"}, {head, good, ""}, {head, none + " 5 a/b?x"}})
            check(bad(l) != null, "refused: " + Arrays.toString(l));

        byte[][] data = {new byte[200_000], new byte[7], new byte[90_000]};
        String[] path = {"scripts/one.igz", "scripts/deep/two.igz", "scripts/deep/three.igz"};
        List<String> lines = new ArrayList<>(Arrays.asList(head));
        java.util.Random r = new java.util.Random(4);
        for (int i = 0; i < 3; ++i) { r.nextBytes(data[i]); lines.add(DriverStore.sha(data[i]) + " " + data[i].length + " " + path[i]); }
        OnlineParts parts = new OnlineParts(lines);
        Map<String, Object[]> pages = new HashMap<>(); // {code, bytes, stated length}
        List<String> asked = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", x -> {
            String p = x.getRequestURI().toString().substring(1);
            synchronized (asked) { asked.add(p); }
            Object[] a = pages.getOrDefault(p, new Object[] {404, new byte[0], 0L});
            if ((Integer) a[0] == 302) x.getResponseHeaders().set("Location", "/elsewhere");
            byte[] b = (byte[]) a[1];
            try { x.sendResponseHeaders((Integer) a[0], b.length == 0 ? -1 : (Long) a[2]); x.getResponseBody().write(b); } catch (IOException ignored) { }
            x.close();
        });
        server.start();
        DriverSources.Web web = u -> {
            if (!u.startsWith(at)) throw new AssertionError("asked for " + u);
            HttpURLConnection h = (HttpURLConnection) new URL("http://127.0.0.1:" + server.getAddress().getPort() + "/" + u.substring(at.length())).openConnection();
            h.setInstanceFollowRedirects(false);
            return h;
        };
        Runnable fine = () -> { for (int i = 0; i < 3; ++i) pages.put(path[i], new Object[] {200, data[i], (long) data[i].length}); };
        File top = Files.createTempDirectory("online-parts").toFile(), dir = new File(top, "parts"), octr = new File(top, "octr");
        AtomicBoolean no = new AtomicBoolean();

        fine.run();
        check(parts.missing(dir).size() == 3 && parts.bytes() == 290_007, "at first all are missing");
        pages.put(path[2], new Object[] {200, data[1], 7L});
        String why = fetch(parts, dir, web, no);
        check(why != null && why.contains("incomplete") && parts.missing(dir).size() == 1 && clean(dir), "a short file is refused, the others stay: " + why);
        byte[] other = data[2].clone(); other[80_000] ^= 1;
        pages.put(path[2], new Object[] {200, other, (long) other.length});
        why = fetch(parts, dir, web, no);
        check(why != null && why.contains("SHA-256") && parts.missing(dir).size() == 1 && clean(dir), "one changed bit is refused: " + why);
        pages.put(path[2], new Object[] {200, Arrays.copyOf(data[2], 90_001), 90_001L});
        why = fetch(parts, dir, web, no);
        check(why != null && why.contains("larger") && parts.missing(dir).size() == 1, "a longer file is refused: " + why);
        for (int code : new int[] {302, 404, 429, 500}) { pages.put(path[2], new Object[] {code, new byte[0], 0L}); why = fetch(parts, dir, web, no); check(why != null && parts.missing(dir).size() == 1, code + " is refused: " + why); }
        check(!asked.contains("elsewhere"), "a redirect is not followed");
        fine.run();
        asked.clear();
        check(String.valueOf(fetch(parts, dir, web, new AtomicBoolean(true))).contains("cancelled") && asked.isEmpty(), "cancelled: nothing is asked for");
        long[] last = {0, 0};
        parts.fetch(dir, web, (d, t) -> { if (d < last[0]) throw new AssertionError("progress goes back"); last[0] = d; last[1] = t; }, no);
        check(parts.missing(dir).isEmpty() && last[0] == 90_000 && last[1] == 90_000 && asked.equals(Arrays.asList(path[2])), "another try fetches only what is missing: " + asked);
        asked.clear();
        check(fetch(parts, dir, web, no) == null && asked.isEmpty(), "nothing missing: no request at all");
        check(fetch(parts, new File(top, "x"), u -> { throw new java.net.UnknownHostException("raw"); }, no).contains("GitHub"), "without a network: said plainly");

        parts.copy(dir, octr);
        for (int i = 0; i < 3; ++i) check(Arrays.equals(data[i], Files.readAllBytes(new File(octr, path[i]).toPath())), "copied " + path[i]);
        Saves.deleteTree(octr);
        Files.write(new File(dir, path[0]).toPath(), new byte[200_000]); // the same size, other bytes
        try { parts.copy(dir, octr); check(false, "a file changed on the phone was taken"); } catch (IOException e) { check(parts.missing(dir).size() == 1, "a file changed on the phone is refused, and fetched again next time"); }
        Saves.deleteTree(top);
        server.stop(0);
        System.out.println("OnlinePartsTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
