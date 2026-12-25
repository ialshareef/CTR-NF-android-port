package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** The mods for this game on GameBanana: their list and one file at a time, only when the player asks. Plain Java
 *  (tests/launcher/ModSourceTest.java, against a server on the computer).
 *
 *  The list is the site's own; what each mod's files are comes from its documented API (api.gamebanana.com). A file is offered only
 *  where the site's scans passed it, and given on only when its size and MD5 are the stated ones. That says the file is the site's,
 *  not that the mod is good: ModPackage checks it afterwards as it does a file picked on the phone. */
final class ModSource {
    private ModSource() { }
    static final int GAME = 26138, PAGE = 50, PAGES = 20, ASK = 25, MAX_LIST = 6 << 20;

    static final class Upload { long id, size, date; String name = "", url = "", md5 = ""; 
        boolean rar() { return ModRar.named(name); }
        /** Whether the app can open such a file. */
        boolean opens() { return rar() || name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip"); }
        String type() { return name.substring(name.lastIndexOf('.') + 1).toUpperCase(java.util.Locale.ROOT); }
        /** Storage to have before it is fetched: the file, what is in it and what is made from it; a RAR file is also made into a ZIP file, and is packed tighter. */
        long room() { return size * (rar() ? 6 : 3) + (200L << 20); }
    }
    static final class Offer {
        long id, date;
        String name = "", author = "", kind = "", version = "";
        boolean sensitive;
        final List<Upload> files = new ArrayList<>(); // newest first
        String page() { return "https://gamebanana.com/mods/" + id; }
    }

    static final DriverSources.Web SITE = url -> {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(12000);
        h.setReadTimeout(20000);
        h.setRequestProperty("User-Agent", "Mozilla/5.0 (mod browser)");
        return h;
    };
    static boolean allowed(String url) { return url.matches("https://(?:[a-z0-9-]+\\.)?gamebanana\\.com/\\S*"); }

    private static HttpURLConnection get(DriverSources.Web web, String url, AtomicBoolean cancel) throws IOException {
        for (int hop = 0; hop < 6; ++hop) {
            if (!allowed(url)) throw new IOException(L.t("عنوان خارج GameBanana، فرُفض", "An address outside GameBanana: refused"));
            final String at = url;
            HttpURLConnection h;
            try {
                h = Net.tries(2, 700, cancel, () -> {
                    HttpURLConnection x = web.open(at);
                    try { x.getResponseCode(); return x; } catch (IOException e) { x.disconnect(); throw e; }
                });
            } catch (IOException | RuntimeException e) { throw e; } catch (Exception e) { throw new IOException(e); }
            int code = h.getResponseCode();
            if (code == 200) return h;
            String to = h.getHeaderField("Location");
            h.disconnect();
            if (code < 301 || code > 308 || to == null) throw new IOException("GameBanana HTTP " + code);
            url = to.startsWith("/") && !to.startsWith("//") ? at.substring(0, at.indexOf('/', 8)) + to : to;
        }
        throw new IOException("GameBanana HTTP redirects");
    }
    private static IOException plain(IOException e) {
        return Net.unreachable(e) ? new IOException(L.t("تعذر الوصول إلى GameBanana. جرّب مرة أخرى أو غيّر الشبكة.", "Could not reach GameBanana. Try again or change the network.")) : e;
    }
    private static void stop(AtomicBoolean cancel) throws IOException { if (cancel.get()) throw new IOException(L.t("أُلغي التنزيل.", "Download cancelled.")); }

    // ---- the list ----
    private static Object json(DriverSources.Web web, String url, AtomicBoolean cancel) throws IOException {
        stop(cancel);
        HttpURLConnection h = get(web, url, cancel);
        try (InputStream in = h.getInputStream()) {
            return MiniJson.parse(new String(DriverStore.read(in, MAX_LIST), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) { throw unread(); } finally { h.disconnect(); }
    }
    private static IOException unread() { return new IOException(L.t("رد غير مفهوم من GameBanana", "GameBanana's reply could not be read")); }
    /** The site writes some signs as HTML does. */
    static String words(String s) { return DriverStore.oneLine(s.replace("&quot;", "\"").replaceAll("&#0*39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&"), 120); }

    static List<Offer> list(DriverSources.Web web, AtomicBoolean cancel) throws IOException {
        try {
            Map<Long, Offer> all = new java.util.LinkedHashMap<>();
            for (int n = 1; n <= PAGES; ++n) {
                Map<String, Object> page = MiniJson.object(json(web, "https://gamebanana.com/apiv11/Mod/Index?_nPerpage=" + PAGE + "&_nPage=" + n + "&_aFilters%5BGeneric_Game%5D=" + GAME, cancel));
                if (!page.containsKey("_aRecords")) throw unread();
                List<Object> records = MiniJson.array(page.get("_aRecords"));
                for (Object x : records) {
                    Map<String, Object> r = MiniJson.object(x);
                    Offer o = new Offer();
                    o.id = MiniJson.number(r, "_idRow", 0);
                    o.name = words(MiniJson.text(r, "_sName"));
                    if (o.id <= 0 || o.name.isEmpty() || Boolean.TRUE.equals(r.get("_bIsObsolete"))) continue;
                    o.author = words(MiniJson.text(MiniJson.object(r.get("_aSubmitter")), "_sName"));
                    o.kind = words(MiniJson.text(MiniJson.object(r.get("_aRootCategory")), "_sName"));
                    o.version = words(MiniJson.text(r, "_sVersion"));
                    o.date = Math.max(MiniJson.number(r, "_tsDateAdded", 0), MiniJson.number(r, "_tsDateModified", 0));
                    o.sensitive = Boolean.TRUE.equals(r.get("_bHasContentRatings"));
                    all.put(o.id, o);
                }
                if (records.isEmpty() || !Boolean.FALSE.equals(MiniJson.object(page.get("_aMetadata")).get("_bIsComplete"))) break;
            }
            List<Offer> out = new ArrayList<>(all.values());
            for (int from = 0; from < out.size(); from += ASK) files(out.subList(from, Math.min(out.size(), from + ASK)), web, cancel);
            out.sort((a, b) -> Long.compare(b.date, a.date));
            return out;
        } catch (IOException e) { throw plain(e); }
    }
    private static void files(List<Offer> some, DriverSources.Web web, AtomicBoolean cancel) throws IOException {
        StringBuilder u = new StringBuilder("https://api.gamebanana.com/Core/Item/Data?return_keys=1");
        for (int i = 0; i < some.size(); ++i) u.append("&itemtype%5B").append(i).append("%5D=Mod&itemid%5B").append(i).append("%5D=").append(some.get(i).id)
            .append("&fields%5B").append(i).append("%5D=Files().aFiles(),Nsfw().bIsNsfw()");
        Object v = json(web, u.toString(), cancel);
        List<Object> l = v instanceof Map ? List.of(v) : MiniJson.array(v);
        if (l.size() != some.size()) throw unread();
        for (int i = 0; i < l.size(); ++i) {
            Map<String, Object> d = MiniJson.object(l.get(i));
            Offer o = some.get(i);
            o.sensitive |= Boolean.TRUE.equals(d.get("Nsfw().bIsNsfw()"));
            for (Object x : MiniJson.object(d.get("Files().aFiles()")).values()) {
                Map<String, Object> f = MiniJson.object(x);
                Upload a = new Upload();
                a.name = DriverStore.oneLine(MiniJson.text(f, "_sFile"), 160);
                a.url = MiniJson.text(f, "_sDownloadUrl");
                a.md5 = MiniJson.text(f, "_sMd5Checksum");
                a.size = MiniJson.number(f, "_nFilesize", -1);
                a.date = MiniJson.number(f, "_tsDateAdded", 0);
                a.id = MiniJson.number(f, "_idRow", 0); // a number, or a number in quotes
                if (!a.name.isEmpty() && allowed(a.url) && a.md5.matches("[0-9a-f]{32}") && a.size > 0 && a.size <= ModPackage.MAX_BYTES
                    && "clean".equals(f.get("_sAvResult")) && "ok".equals(f.get("_sAnalysisResult")) && !Boolean.TRUE.equals(f.get("_bIsArchived"))) o.files.add(a);
            }
            o.files.sort((a, b) -> a.date != b.date ? Long.compare(b.date, a.date) : Long.compare(b.id, a.id));
        }
    }

    // ---- one file ----
    /** The file, complete and with the stated MD5, at `to`; else a reason, and nothing left there. */
    static void download(Upload f, File to, DriverSources.Web web, DriverSources.Progress p, AtomicBoolean cancel) throws IOException {
        boolean whole = false;
        long done = 0;
        HttpURLConnection h = null;
        try {
            MessageDigest d;
            try { d = MessageDigest.getInstance("MD5"); } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
            stop(cancel);
            h = get(web, f.url, cancel);
            try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(to)) {
                byte[] b = new byte[1 << 16];
                for (int n; (n = in.read(b)) > 0; ) {
                    stop(cancel);
                    if ((done += n) > f.size) throw new IOException(L.t("الملف أكبر من المتوقع", "The file is larger than expected"));
                    d.update(b, 0, n);
                    out.write(b, 0, n);
                    p.at(done, f.size);
                }
            }
            if (done != f.size) throw new IOException(L.t("الملف ناقص (", "The file is incomplete (") + done + " / " + f.size + ").");
            StringBuilder hex = new StringBuilder();
            for (byte x : d.digest()) hex.append(String.format("%02x", x));
            if (!hex.toString().equals(f.md5)) throw new IOException(L.t("بصمة الملف لا تطابق المنشورة في الموقع: الملف تالف. لم يُضف.", "The file does not match the site's checksum: it is damaged. Not added."));
            whole = true;
        } catch (IOException e) {
            stop(cancel);
            if (done > 0 && done < f.size && (e instanceof java.net.SocketException || e instanceof java.net.SocketTimeoutException || e instanceof java.net.ProtocolException || e instanceof java.io.EOFException || "Premature EOF".equals(e.getMessage())))
                throw new IOException(L.t("انقطع التنزيل: ", "The download broke off: ") + done + " / " + f.size);
            throw plain(e);
        } finally {
            if (h != null) h.disconnect();
            if (!whole) to.delete();
        }
    }
}
