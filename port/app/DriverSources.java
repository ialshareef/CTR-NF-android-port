package dev.ctrnf.testapp;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** The driver repositories (drivers/sources.txt) on GitHub: their release lists and one package at a time, only when the player asks.
 *  Plain Java (tests/launcher/DriverSourcesTest.java, against a server on the computer).
 *
 *  A package is offered only from its own repository's releases and only when GitHub states its SHA-256; it is given on only when
 *  size and SHA-256 are the stated ones. Redirects are followed one by one and only to GitHub's own hosts, over HTTPS. */
final class DriverSources {
    private DriverSources() { }
    static final int RELEASES = 30, MAX_LIST = 6 << 20;
    static final long FRESH_MS = 6 * 3600_000L;

    static final class Offer {
        DriverMatch.Source source;
        String tag = "", title = "", file = "", url = "", sha = "", date = "", notes = "";
        long size;
        boolean pre;
        String page() { return source.page() + "/tag/" + tag; }
    }

    /** How a connection is made (tests: to their own server). Redirects must not be followed by it. */
    interface Web { HttpURLConnection open(String url) throws IOException; }
    static final Web GITHUB = url -> {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(12000);
        h.setReadTimeout(20000);
        h.setRequestProperty("User-Agent", "gpu-driver-manager");
        h.setRequestProperty("Accept", url.startsWith("https://api.github.com/") ? "application/vnd.github+json" : "*/*");
        return h;
    };
    static boolean allowed(String url) { return url.matches("https://(?:api\\.github\\.com|github\\.com|objects\\.githubusercontent\\.com|release-assets\\.githubusercontent\\.com)/\\S*"); }

    private static HttpURLConnection get(Web web, String url) throws IOException {
        for (int hop = 0; hop < 6; ++hop) {
            if (!allowed(url)) throw new IOException(L.t("عنوان خارج GitHub، فرُفض", "An address outside GitHub: refused"));
            final String at = url;
            HttpURLConnection h;
            try {
                h = Net.tries(2, 700, null, () -> {
                    HttpURLConnection x = web.open(at);
                    try { x.getResponseCode(); return x; } catch (IOException e) { x.disconnect(); throw e; }
                });
            } catch (IOException | RuntimeException e) { throw e; } catch (Exception e) { throw new IOException(e); }
            int code = h.getResponseCode();
            if (code == 200) return h;
            String to = h.getHeaderField("Location");
            h.disconnect();
            if (code == 403 || code == 429) throw new IOException(L.t("رفض GitHub الطلب مؤقتًا (حد الطلبات). جرّب لاحقًا.", "GitHub refused the request for now (rate limit). Try again later."));
            if (code < 301 || code > 308 || to == null) throw new IOException("GitHub HTTP " + code);
            url = to;
        }
        throw new IOException("GitHub HTTP redirects");
    }
    /** What went wrong, for the player; the sentences made here pass unchanged. */
    private static IOException plain(IOException e) {
        return (IOException) Net.plain(e); // an IOException in, an IOException out
    }

    /** The package suggested for a GPU (drivers/recommended.txt), known without asking GitHub; null: its source is not in the list. */
    static Offer of(DriverMatch.Pick p, List<DriverMatch.Source> sources) {
        for (DriverMatch.Source s : sources) if (s.id.equals(p.source)) {
            Offer o = new Offer();
            o.source = s; o.tag = p.tag; o.file = p.file; o.sha = p.sha; o.size = p.size; o.date = p.date;
            o.url = "https://github.com/" + s.repo + "/releases/download/" + p.tag + "/" + p.file;
            return o;
        }
        return null;
    }

    // ---- lists ----
    /** The packages in a reply of GitHub's releases API, newest first as it gives them. */
    static List<Offer> parse(DriverMatch.Source s, String json) throws IOException {
        Object v;
        try { v = MiniJson.parse(json); } catch (IllegalArgumentException e) { throw new IOException(L.t("رد غير مفهوم من GitHub", "GitHub's reply could not be read")); }
        if (!(v instanceof List)) throw new IOException(L.t("رد غير مفهوم من GitHub", "GitHub's reply could not be read"));
        List<Offer> out = new ArrayList<>();
        String own = "https://github.com/" + s.repo + "/releases/download/";
        for (Object r : MiniJson.array(v)) {
            Map<String, Object> rel = MiniJson.object(r);
            if (Boolean.TRUE.equals(rel.get("draft"))) continue;
            for (Object x : MiniJson.array(rel.get("assets"))) {
                Map<String, Object> a = MiniJson.object(x);
                Offer o = new Offer();
                o.source = s;
                o.file = MiniJson.text(a, "name"); o.url = MiniJson.text(a, "browser_download_url"); o.size = MiniJson.number(a, "size", -1);
                String digest = MiniJson.text(a, "digest");
                if (!s.takes(o.file) || !o.url.startsWith(own) || !allowed(o.url) || o.size < 1000 || o.size > DriverStore.MAX_PACKAGE || !digest.matches("sha256:[0-9a-f]{64}")) continue;
                o.sha = digest.substring(7);
                o.tag = MiniJson.text(rel, "tag_name");
                o.title = DriverStore.oneLine(MiniJson.text(rel, "name"), 120);
                String d = MiniJson.text(rel, "published_at");
                o.date = d.length() >= 10 ? d.substring(0, 10) : "";
                o.notes = MiniJson.text(rel, "body");
                if (o.notes.length() > 6000) o.notes = o.notes.substring(0, 6000) + "…";
                o.pre = Boolean.TRUE.equals(rel.get("prerelease"));
                out.add(o);
            }
        }
        return out;
    }
    /** One repository's list: the kept one while it is fresh, else GitHub's; when that fails the kept one, however old, if there is one.
     *  `age` receives how old the list is, in ms; a failure is thrown only when there is nothing to show. */
    static List<Offer> list(DriverMatch.Source s, File keep, boolean again, Web web, long now, long[] age) throws IOException {
        File f = new File(keep, s.id + ".json");
        long old = f.isFile() ? Math.max(0, now - f.lastModified()) : -1;
        age[0] = old;
        if (old >= 0 && old < FRESH_MS && !again) try { return parse(s, new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (IOException damaged) { f.delete(); old = -1; }
        try {
            HttpURLConnection h = get(web, "https://api.github.com/repos/" + s.repo + "/releases?per_page=" + RELEASES);
            byte[] b;
            try (InputStream in = h.getInputStream()) { b = DriverStore.read(in, MAX_LIST); } finally { h.disconnect(); }
            List<Offer> out = parse(s, new String(b, StandardCharsets.UTF_8));
            keep.mkdirs();
            File t = new File(keep, s.id + ".new");
            Files.write(t.toPath(), b);
            Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            f.setLastModified(now);
            age[0] = 0;
            return out;
        } catch (IOException e) {
            if (old >= 0) return parse(s, new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            throw plain(e);
        }
    }

    // ---- one package ----
    interface Progress { void at(long done, long total); }
    /** The package, complete and with the stated SHA-256; else a reason. Kept in memory only: nothing is left on the phone when it fails. */
    static byte[] download(Offer o, Web web, Progress p, AtomicBoolean cancel) throws IOException {
        byte[] out = new byte[Math.toIntExact(o.size)];
        int done = 0;
        HttpURLConnection h = null;
        try {
            h = get(web, o.url);
            try (InputStream in = h.getInputStream()) {
                byte[] b = new byte[1 << 16];
                for (int n; (n = in.read(b)) > 0; ) {
                    if (cancel.get()) throw new IOException(L.t("أُلغي التنزيل.", "Download cancelled."));
                    if (done + n > out.length) throw new IOException(L.t("الملف أكبر من المتوقع", "The file is larger than expected"));
                    System.arraycopy(b, 0, out, done, n);
                    done += n;
                    p.at(done, o.size);
                }
            }
        } catch (IOException e) {
            if (cancel.get()) throw new IOException(L.t("أُلغي التنزيل.", "Download cancelled."));
            if (done > 0 && (e instanceof java.net.SocketException || e instanceof java.net.SocketTimeoutException || e instanceof java.net.ProtocolException || e instanceof java.io.EOFException || "Premature EOF".equals(e.getMessage())))
                throw new IOException(L.t("انقطع التنزيل: ", "The download broke off: ") + done + " / " + o.size);
            throw plain(e);
        } finally { if (h != null) h.disconnect(); }
        if (done != out.length) throw new IOException(L.t("الملف ناقص (", "The file is incomplete (") + done + " / " + o.size + ").");
        if (!DriverStore.sha(out).equals(o.sha)) throw new IOException(L.t("بصمة SHA-256 لا تطابق المنشورة: الملف تالف أو ليس الأصلي. لم يُثبَّت.", "The SHA-256 does not match the published one: the file is damaged or not the original. Not installed."));
        return out;
    }
}
