package dev.ctrnf.testapp;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** The list of mods and their downloads (ModSource.java) against a small server on this computer standing for GameBanana.
 *  Run: tests/launcher/run.sh */
public class ModSourceTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final Map<String, Object[]> pages = new HashMap<>(); // path (without its query where the query is not in it) -> {code, bytes, location, stated length}
    static final List<String> asked = new ArrayList<>();
    static final AtomicBoolean no = new AtomicBoolean();

    static String record(int id, String name, int date, String more) {
        return "{\"_idRow\":" + id + ",\"_sName\":\"" + name + "\",\"_tsDateAdded\":5,\"_tsDateModified\":" + date + ",\"_aSubmitter\":{\"_sName\":\"somebody\"},\"_aRootCategory\":{\"_sName\":\"Tracks\"},\"_sVersion\":\"1.0\"" + more + "}";
    }
    static String page(boolean last, String... records) { return "{\"_aMetadata\":{\"_nRecordCount\":3,\"_bIsComplete\":" + last + "},\"_aRecords\":[" + String.join(",", records) + "]}"; }
    static String file(int id, String name, int date, String av, String md5, String url) {
        return "\"" + id + "\":{\"_idRow\":" + (id % 2 == 0 ? "" + id : "\"" + id + "\"") + ",\"_sFile\":\"" + name + "\",\"_nFilesize\":300000,\"_tsDateAdded\":" + date + ",\"_sDownloadUrl\":\"" + url + "\",\"_sMd5Checksum\":\"" + md5 + "\",\"_sAvResult\":\"" + av + "\",\"_sAnalysisResult\":\"ok\"}";
    }
    static String files(boolean nsfw, String... files) { return "{\"Files().aFiles()\":{" + String.join(",", files) + "},\"Nsfw().bIsNsfw()\":" + nsfw + "}"; }
    static void put(String path, int code, byte[] body, String to, Long stated) { pages.put(path, new Object[] {code, body, to, stated}); }
    static void text(String path, String body) { put(path, 200, body.getBytes(StandardCharsets.UTF_8), null, null); }
    static String why(ModSource.Upload f, File to, DriverSources.Web web, AtomicBoolean cancel) {
        try { ModSource.download(f, to, web, (d, t) -> { }, cancel); return null; } catch (IOException e) { return String.valueOf(e.getMessage()); }
    }
    static String whyList(DriverSources.Web web) { try { ModSource.list(web, no); return null; } catch (IOException e) { return String.valueOf(e.getMessage()); } }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        byte[] data = new byte[300_000];
        new java.util.Random(1).nextBytes(data);
        StringBuilder m = new StringBuilder();
        for (byte b : java.security.MessageDigest.getInstance("MD5").digest(data)) m.append(String.format("%02x", b));
        String md5 = m.toString(), dl = "https://gamebanana.com/dl/";
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", x -> {
            String path = x.getRequestURI().toString();
            synchronized (asked) { asked.add(path); }
            Object[] p = pages.get(path);
            if (p == null) p = pages.get(x.getRequestURI().getPath());
            if (p == null) p = new Object[] {404, new byte[0], null, null};
            if (p[2] != null) x.getResponseHeaders().set("Location", (String) p[2]);
            byte[] b = (byte[]) p[1];
            try { x.sendResponseHeaders((Integer) p[0], p[3] != null ? (Long) p[3] : b.length == 0 ? -1 : b.length); x.getResponseBody().write(b); } catch (IOException ignored) { }
            x.close();
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
        server.start();
        int port = server.getAddress().getPort();
        DriverSources.Web web = url -> {
            HttpURLConnection h = (HttpURLConnection) new URL(url.replaceFirst("https://[^/]+", "http://127.0.0.1:" + port)).openConnection();
            h.setInstanceFollowRedirects(false);
            h.setConnectTimeout(3000); h.setReadTimeout(3000);
            return h;
        };
        String list = "/apiv11/Mod/Index?_nPerpage=50&_nPage=%d&_aFilters%%5BGeneric_Game%%5D=26138", details = "/Core/Item/Data";
        text(String.format(list, 1), page(false, record(1, "Tom &amp; Jerry&#039;s", 10, ""), record(2, "Old", 9, ",\"_bIsObsolete\":true")));
        text(String.format(list, 2), page(true, record(3, "Newest", 30, ",\"_bHasContentRatings\":true"), record(4, "No files", 20, "")));
        text(details, "[" + files(false, file(11, "a_1.zip", 1, "clean", md5, dl + 11), file(12, "a_2.zip", 2, "clean", md5, dl + 12), file(13, "virus.zip", 3, "infected", md5, dl + 13), file(14, "else.zip", 4, "clean", md5, "https://example.com/x"), file(15, "sum.zip", 5, "clean", "?", dl + 15))
            + "," + files(false, file(16, "b.rar", 1, "clean", md5, dl + 16)) + ",{\"Files().aFiles()\":[],\"Nsfw().bIsNsfw()\":false}]");
        List<ModSource.Offer> l = ModSource.list(web, no);
        check(l.size() == 3 && l.get(0).id == 3 && l.get(1).id == 4 && l.get(2).id == 1, "both pages, newest first, no obsolete one");
        ModSource.Offer tom = l.get(2);
        check(tom.name.equals("Tom & Jerry's") && tom.author.equals("somebody") && tom.kind.equals("Tracks") && tom.page().equals("https://gamebanana.com/mods/1"), "what a mod is: " + tom.name);
        check(tom.files.size() == 2 && tom.files.get(0).id == 12 && tom.files.get(0).opens(), "files: newest first; none unscanned, from elsewhere or without a checksum");
        check(l.get(0).sensitive && !tom.sensitive && l.get(0).files.get(0).rar() && l.get(0).files.get(0).opens() && !tom.files.get(0).rar() && tom.files.get(0).opens() && l.get(1).files.isEmpty(), "marked: sensitive, RAR, no files");
        check(asked.size() == 3, "three requests: " + asked.size());
        text(details, "[{}]");
        check(String.valueOf(whyList(web)).contains("could not be read"), "details that do not fit the list");
        text(String.format(list, 1), "<html>");
        check(String.valueOf(whyList(web)).contains("could not be read"), "a page in place of the list");
        put(String.format(list, 1), 503, new byte[0], null, null);
        check("GameBanana HTTP 503".equals(whyList(web)), "the site is down");
        check(String.valueOf(whyList(u -> { throw new java.net.UnknownHostException("x"); })).startsWith("Could not reach GameBanana"), "no network");

        File dir = Files.createTempDirectory("modsource").toFile(), to = new File(dir, "m.zip");
        try {
            ModSource.Upload f = tom.files.get(0);
            put("/dl/12", 302, new byte[0], "https://files.gamebanana.com/mods/a_2.zip", null);
            put("/mods/a_2.zip", 200, data, null, null);
            check(why(f, to, web, no) == null && java.util.Arrays.equals(Files.readAllBytes(to.toPath()), data), "a file, through the site's own redirect");
            to.delete();
            byte[] other = data.clone();
            other[7] ^= 1;
            put("/mods/a_2.zip", 200, other, null, null);
            check(String.valueOf(why(f, to, web, no)).contains("checksum") && !to.exists(), "a changed file is refused, nothing left");
            put("/mods/a_2.zip", 200, java.util.Arrays.copyOf(data, 1000), null, null);
            check(String.valueOf(why(f, to, web, no)).contains("incomplete") && !to.exists(), "a short file");
            put("/mods/a_2.zip", 200, java.util.Arrays.copyOf(data, 1000), null, 300000L);
            check(why(f, to, web, no) != null && !to.exists(), "a file cut on the way");
            put("/mods/a_2.zip", 200, java.util.Arrays.copyOf(data, 300_001), null, null);
            check(String.valueOf(why(f, to, web, no)).contains("larger") && !to.exists(), "a longer file");
            for (String away : new String[] {"https://example.com/x", "http://files.gamebanana.com/x", "https://gamebanana.com.example.com/x", "https://gamebanana.com@example.com/x", "//example.com/x"}) {
                put("/dl/12", 302, new byte[0], away, null);
                check(String.valueOf(why(f, to, web, no)).contains("refused") && !to.exists(), "a redirect to " + away);
            }
            put("/dl/12", 302, new byte[0], "/dl/12", null);
            check(String.valueOf(why(f, to, web, no)).contains("redirects"), "redirects without end");
            put("/dl/12", 200, data, null, null);
            AtomicBoolean cancel = new AtomicBoolean();
            try { ModSource.download(f, to, web, (d, t) -> cancel.set(true), cancel); check(false, "cancelled"); } catch (IOException e) { check(e.getMessage().contains("cancelled") && !to.exists(), "cancelled: nothing left"); }
        } finally { Saves.deleteTree(dir); server.stop(0); }
        System.out.println("ModSourceTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
