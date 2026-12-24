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
import java.util.regex.Pattern;

/** Release lists and downloads (DriverSources.java) against a small server on this computer standing for GitHub: whole files, cut
 *  ones, wrong ones, redirects, refusals, no network, cancelling, and the kept list. Run: tests/launcher/run.sh */
public class DriverSourcesTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final Map<String, Object[]> pages = new HashMap<>(); // path -> {code, bytes, location, stated length}
    static final List<String> asked = new ArrayList<>();
    static DriverMatch.Source source;
    static final String DL = "https://github.com/dev/drivers/releases/download/";

    static String asset(String name, String url, long size, String digest) { return "{\"name\":\"" + name + "\",\"browser_download_url\":\"" + url + "\",\"size\":" + size + ",\"digest\":" + (digest == null ? "null" : "\"" + digest + "\"") + "}"; }
    static String release(String tag, boolean draft, String... assets) {
        return "{\"tag_name\":\"" + tag + "\",\"name\":\"Release " + tag + "\",\"draft\":" + draft + ",\"prerelease\":true,\"published_at\":\"2026-12-01T10:00:00Z\",\"body\":\"line \\u0031\\nline 2\",\"assets\":[" + String.join(",", assets) + "]}";
    }
    static String why(DriverSources.Offer o, DriverSources.Web web, AtomicBoolean cancel) {
        try { DriverSources.download(o, web, (d, t) -> { }, cancel); return null; } catch (IOException e) { return String.valueOf(e.getMessage()); }
    }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        source = new DriverMatch.Source();
        source.id = "dev"; source.repo = "dev/drivers"; source.author = "Dev"; source.take = Pattern.compile("(?i)turnip.*\\.zip"); source.leave = Pattern.compile("(?i).*magisk.*");
        byte[] data = new byte[300_000];
        new java.util.Random(1).nextBytes(data);
        String sha = DriverStore.sha(data), ok = "sha256:" + sha;
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", x -> {
            String path = x.getRequestURI().toString();
            synchronized (asked) { asked.add(path); }
            Object[] p = pages.get(path);
            if (p == null) p = new Object[] {404, new byte[0], null, null};
            if (p[2] != null) x.getResponseHeaders().set("Location", (String) p[2]);
            byte[] b = (byte[]) p[1];
            try {
                x.sendResponseHeaders((Integer) p[0], p[3] != null ? (Long) p[3] : b.length == 0 ? -1 : b.length);
                x.getResponseBody().write(b);
            } catch (IOException ignored) { }
            x.close();
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
        server.start();
        int port = server.getAddress().getPort();
        DriverSources.Web web = url -> { // the host becomes the first part of the path
            HttpURLConnection h = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/" + url.substring(8)).openConnection();
            h.setInstanceFollowRedirects(false);
            h.setReadTimeout(5000);
            return h;
        };
        File keep = Files.createTempDirectory("lists").toFile();
        try {
            // ---- the list
            String json = "[" + release("v2", false, asset("Turnip_2.zip", DL + "v2/Turnip_2.zip", data.length, ok), asset("Turnip_2-MAGISK.zip", DL + "v2/Turnip_2-MAGISK.zip", data.length, ok),
                asset("Qualcomm.zip", DL + "v2/Qualcomm.zip", data.length, ok), asset("turnip_nosum.zip", DL + "v2/turnip_nosum.zip", data.length, null), asset("turnip_md5.zip", DL + "v2/turnip_md5.zip", data.length, "md5:123"),
                asset("turnip_else.zip", "https://github.com/other/repo/releases/download/v2/turnip_else.zip", data.length, ok), asset("turnip_host.zip", "https://evil.example/turnip_host.zip", data.length, ok),
                asset("turnip_huge.zip", DL + "v2/turnip_huge.zip", 1L << 40, ok), asset("turnip_neg.zip", DL + "v2/turnip_neg.zip", -5, ok)) + "," + release("v3", true, asset("Turnip_3.zip", DL + "v3/Turnip_3.zip", data.length, ok)) + ","
                + release("v1", false, asset("Turnip_1.zip", DL + "v1/Turnip_1.zip", data.length, ok)) + "]";
            List<DriverSources.Offer> l = DriverSources.parse(source, json);
            check(l.size() == 2 && l.get(0).file.equals("Turnip_2.zip") && l.get(1).tag.equals("v1"), "only this repository's packages with a SHA-256 and a sane size, no drafts: " + l.size());
            DriverSources.Offer o = l.get(0);
            check(o.sha.equals(sha) && o.size == data.length && o.date.equals("2026-12-01") && o.notes.equals("line 1\nline 2") && o.pre && o.page().equals("https://github.com/dev/drivers/releases/tag/v2"), "date, notes, size, page");
            for (String bad : new String[] {"", "{\"message\":\"Not Found\"}", "<html>", "[{\"tag_name\":"}) try { DriverSources.parse(source, bad); check(false, "read: " + bad); } catch (IOException e) { ++passed; }

            String api = "/api.github.com/repos/dev/drivers/releases?per_page=" + DriverSources.RELEASES;
            pages.put(api, new Object[] {200, json.getBytes("UTF-8"), null, null});
            long now = 1_800_000_000_000L;
            long[] age = {-5};
            check(DriverSources.list(source, keep, false, web, now, age).size() == 2 && age[0] == 0 && asked.size() == 1, "fetched");
            check(DriverSources.list(source, keep, false, web, now + 3600_000, age).size() == 2 && asked.size() == 1 && age[0] == 3600_000, "asked again within hours: the kept list, no request");
            DriverSources.list(source, keep, true, web, now + 3600_000, age);
            check(asked.size() == 2 && age[0] == 0, "refreshed on request");
            pages.put(api, new Object[] {403, new byte[0], null, null});
            check(DriverSources.list(source, keep, false, web, now + 99 * 3600_000L, age).size() == 2 && age[0] > DriverSources.FRESH_MS, "GitHub refuses: the kept list, with its age");
            DriverSources.Web off = url -> { throw new java.net.UnknownHostException("api.github.com"); };
            check(DriverSources.list(source, keep, true, off, now + 99 * 3600_000L, age).size() == 2, "no network: the kept list");
            DriverCache.delete(keep);
            try { DriverSources.list(source, keep, false, web, now, age); check(false, "a list from nothing"); } catch (IOException e) { check(e.getMessage().contains("rate limit"), "refused and nothing kept: " + e.getMessage()); }
            try { DriverSources.list(source, keep, false, off, now, age); check(false, "a list from nothing"); } catch (IOException e) { check(e.getMessage().contains("Could not reach GitHub"), "no network and nothing kept: " + e.getMessage()); }
            pages.put(api, new Object[] {200, "<html>".getBytes(), null, null});
            try { DriverSources.list(source, keep, false, web, now, age); check(false, "a list from HTML"); } catch (IOException e) { check(!new File(keep, "dev.json").exists(), "a reply that cannot be read is not kept"); }

            // ---- a package
            String at = "/github.com/dev/drivers/releases/download/v2/Turnip_2.zip", cdn = "https://release-assets.githubusercontent.com/x?sig=1", cdnAt = cdn.substring(7);
            pages.put(at, new Object[] {302, new byte[0], cdn, null});
            pages.put(cdnAt, new Object[] {200, data, null, null});
            long[] seen = {0, 0};
            byte[] got = DriverSources.download(o, web, (d, t) -> { seen[0] = d; seen[1] = t; }, new AtomicBoolean());
            check(Arrays.equals(got, data) && seen[0] == data.length && seen[1] == data.length, "downloaded over GitHub's redirect, with progress");
            byte[] wrong = data.clone();
            wrong[1234] ^= 1;
            pages.put(cdnAt, new Object[] {200, wrong, null, null});
            check(why(o, web, new AtomicBoolean()).contains("SHA-256"), "one bit differs: refused");
            pages.put(cdnAt, new Object[] {200, Arrays.copyOf(data, 1000), null, null});
            check(why(o, web, new AtomicBoolean()).contains("incomplete"), "shorter than stated: refused");
            pages.put(cdnAt, new Object[] {200, Arrays.copyOf(data, 200_000), null, (long) data.length});
            String broke = why(o, web, new AtomicBoolean());
            check(broke.contains("broke off") || broke.contains("incomplete"), "the connection breaks: " + broke);
            pages.put(cdnAt, new Object[] {200, Arrays.copyOf(data, data.length + 1), null, null});
            check(why(o, web, new AtomicBoolean()).contains("larger"), "longer than stated: refused");
            pages.put(cdnAt, new Object[] {500, new byte[0], null, null});
            check(why(o, web, new AtomicBoolean()).contains("HTTP 500"), "a server error");
            pages.put(cdnAt, new Object[] {200, data, null, null});
            check(why(o, web, new AtomicBoolean(true)).contains("cancelled"), "cancelled");
            for (String to : new String[] {"http://github.com/x", "https://evil.example/x", "https://github.com.evil.example/x", "https://github.com@evil.example/x", "file:///etc/passwd", "/relative"}) {
                pages.put(at, new Object[] {302, new byte[0], to, null});
                check(why(o, web, new AtomicBoolean()).contains("refused"), "a redirect to " + to + " is not followed");
            }
            pages.put(at, new Object[] {302, new byte[0], DL + "v2/Turnip_2.zip", null});
            check(why(o, web, new AtomicBoolean()).contains("redirects"), "redirects without end");
            check(why(o, off, new AtomicBoolean()).contains("Could not reach GitHub"), "no network");
        } finally { server.stop(0); DriverCache.delete(keep); }
        System.out.println("DriverSourcesTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
