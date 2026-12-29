package dev.ctrnf.testapp;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** OCTR's pictures and its few files in the game's own formats: not in the app, but fetched from OCTR's own repository when the
 *  player turns online play on. bundle.py lists them (fetch.txt): the address of one exact version, then for each file its
 *  SHA-256, size and path. Plain Java (tests/launcher/OnlinePartsTest.java). */
final class OnlineParts {
    static final class Part { String sha, path; int size; }

    final String base;
    final List<Part> all = new ArrayList<>();

    OnlineParts(List<String> lines) throws IOException {
        String from = lines.isEmpty() ? "" : lines.get(0);
        if (!from.matches("# https://raw\\.githubusercontent\\.com/[A-Za-z0-9-]+/[A-Za-z0-9._-]+/[0-9a-f]{40}/")) throw new IOException("the list of online files is damaged");
        base = from.substring(2);
        for (String line : lines.subList(1, lines.size())) {
            String[] w = line.split(" ", 3);
            if (w.length != 3 || !w[0].matches("[0-9a-f]{64}") || !w[1].matches("[1-9]\\d{0,6}") || !w[2].matches("[A-Za-z0-9_-]+(/[A-Za-z0-9_-][A-Za-z0-9._-]*)+"))
                throw new IOException("the list of online files is damaged");
            Part p = new Part();
            p.sha = w[0]; p.size = Integer.parseInt(w[1]); p.path = w[2];
            all.add(p);
        }
        if (all.isEmpty()) throw new IOException("the list of online files is damaged");
    }

    long bytes() { long n = 0; for (Part p : all) n += p.size; return n; }

    /** By name and size: a file gets its name here only after its hash was right, and copy() looks at that again. */
    List<Part> missing(File dir) {
        List<Part> out = new ArrayList<>();
        for (Part p : all) { File f = new File(dir, p.path); if (!f.isFile() || f.length() != p.size) out.add(p); }
        return out;
    }

    /** Fetches what is missing. A part that is there stays when a later one fails, so another try goes on from it. */
    void fetch(File dir, DriverSources.Web web, DriverSources.Progress progress, AtomicBoolean cancel) throws IOException {
        List<Part> need = missing(dir);
        long total = 0, before = 0;
        for (Part p : need) total += p.size;
        for (Part p : need) {
            if (cancel.get()) throw new IOException(L.t("أُلغي التنزيل.", "Download cancelled."));
            final long from = before, whole = total;
            byte[] data;
            try { data = one(p, web, n -> progress.at(from + n, whole), cancel); } catch (IOException e) { throw (IOException) Net.plain(e); }
            File to = new File(dir, p.path), part = new File(to.getPath() + ".part");
            to.getParentFile().mkdirs();
            Files.write(part.toPath(), data);
            Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
            before += p.size;
        }
    }

    private byte[] one(Part p, DriverSources.Web web, java.util.function.IntConsumer at, AtomicBoolean cancel) throws IOException {
        HttpURLConnection h;
        try {
            h = Net.tries(2, 700, cancel, () -> {
                HttpURLConnection x = web.open(base + p.path);
                try { x.getResponseCode(); return x; } catch (IOException e) { x.disconnect(); throw e; }
            });
        } catch (IOException | RuntimeException e) { throw e; } catch (Exception e) { throw new IOException(e); }
        try {
            int code = h.getResponseCode();
            if (code == 403 || code == 429) throw new IOException(L.t("رفض GitHub الطلب مؤقتًا (حد الطلبات). جرّب لاحقًا.", "GitHub refused the request for now (rate limit). Try again later."));
            if (code != 200) throw new IOException("GitHub HTTP " + code); // this address never sends one elsewhere
            byte[] out = new byte[p.size + 1];
            int done = 0;
            try (InputStream in = h.getInputStream()) {
                for (int n; done < out.length && (n = in.read(out, done, Math.min(1 << 16, out.length - done))) > 0; ) {
                    if (cancel.get()) throw new IOException(L.t("أُلغي التنزيل.", "Download cancelled."));
                    done += n;
                    at.accept(Math.min(done, p.size));
                }
            }
            if (done > p.size) throw new IOException(L.t("الملف أكبر من المتوقع", "The file is larger than expected"));
            if (done < p.size) throw new IOException(L.t("الملف ناقص (", "The file is incomplete (") + done + " / " + p.size + ").");
            byte[] data = java.util.Arrays.copyOf(out, p.size);
            if (!DriverStore.sha(data).equals(p.sha)) throw wrong();
            return data;
        } finally { h.disconnect(); }
    }
    private static IOException wrong() { return new IOException(L.t("بصمة SHA-256 لا تطابق المنشورة: الملف تالف أو ليس الأصلي. لم يُثبَّت.", "The SHA-256 does not match the published one: the file is damaged or not the original. Not installed.")); }

    /** Puts the files where OCTR's scripts look for them. */
    void copy(File dir, File octr) throws IOException {
        for (Part p : all) {
            File to = new File(octr, p.path);
            if (to.isFile() && to.length() == p.size) continue;
            byte[] data = Files.readAllBytes(new File(dir, p.path).toPath());
            if (!DriverStore.sha(data).equals(p.sha)) { new File(dir, p.path).delete(); throw wrong(); }
            to.getParentFile().mkdirs();
            Files.write(to.toPath(), data);
        }
    }
}
