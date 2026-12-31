package dev.ctrnf.testapp;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

/** App updates from the project's own GitHub Releases, and nowhere else.
 *  - check(): the newest published (not draft) release of ialshareef/CTR-NF-android-port in the player's channel
 *    (stable, or beta too: betas()), compared with the installed version (versionCode from the release's update.json when it has one, else the version names).
 *  - download(): its APK, with progress and cancel, into the app's cache; size and SHA-256 checked (update.json,
 *    else SHA256SUMS.txt of the same release), then the file itself: same package, newer versionCode, Android
 *    version, and a signature the installed app accepts (the same key, or a key rotated from it).
 *  - install(): Android's PackageInstaller with the user's confirmation; never silent.
 *  Nothing here runs on the UI thread; no failure here stops the game from starting. */
final class Updater {
    static final String REPO = "ialshareef/CTR-NF-android-port";
    static final String PAGE = "https://github.com/" + REPO + "/releases";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases?per_page=20";
    private static final String DOWNLOADS = "https://github.com/" + REPO + "/releases/download/";
    static final String STATUS_ACTION = "dev.ctrnf.testapp.INSTALL_STATUS";

    static String channelName(boolean pre) { return pre ? L.t("تجريبي", "Beta") : L.t("مستقر", "Stable"); }
    static final class Release {
        String tag, name, notes = "", url, apkName, apkUrl, sumsUrl, infoUrl, sha256;
        String versionName;
        long versionCode = -1, apkSize = -1;
        int minSdk;
        boolean pre;
        String channelName() { return Updater.channelName(pre); }
    }
    static final class Result {
        Release latest;
        boolean newer;
        String error; // a sentence for the user
        boolean offline;
    }

    /** The result of the last check in this run of the app (About shows it; null: none yet). */
    static volatile Result last;

    static String installedName(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }
    static long installedCode(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode(); } catch (Exception e) { return -1; }
    }

    static boolean online(Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        NetworkCapabilities n = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return n != null && n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private static HttpURLConnection open(String url, int timeoutMs) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(timeoutMs);
        h.setReadTimeout(timeoutMs);
        h.setRequestProperty("User-Agent", "CTR-NF-Android-updater");
        h.setRequestProperty("Accept", url.startsWith("https://api.github.com/") ? "application/vnd.github+json" : "*/*");
        h.setInstanceFollowRedirects(true); // github.com download links redirect to GitHub's file host (https to https)
        return h;
    }
    private static String text(String url, int max) throws Exception { return Net.tries(2, 1000, null, () -> textOnce(url, max)); }
    private static String textOnce(String url, int max) throws Exception {
        HttpURLConnection h = open(url, 8000);
        try {
            int code = h.getResponseCode();
            if (code == 403 || code == 429) throw new Exception(L.t("رفض GitHub الطلب مؤقتًا (حد الطلبات). جرّب لاحقًا.", "GitHub refused the request for now (rate limit). Try again later."));
            if (code != 200) throw new Exception("GitHub HTTP " + code);
            try (InputStream in = h.getInputStream()) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[16384];
                for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); if (out.size() > max) throw new Exception("reply too large"); }
                return out.toString("UTF-8");
            }
        } finally { h.disconnect(); }
    }

    /** Version names such as 0.7-beta, 1.2.0-beta.5, 1.0: numbers first, then the stage (test < alpha < beta < rc < none), then the
     *  stage's own number (beta.9 < beta.10). */
    static int compare(String a, String b) {
        String[] x = split(a), y = split(b);
        String[] nx = x[0].split("\\."), ny = y[0].split("\\.");
        for (int i = 0; i < Math.max(nx.length, ny.length); ++i) {
            long p = i < nx.length ? num(nx[i]) : 0, q = i < ny.length ? num(ny[i]) : 0;
            if (p != q) return Long.compare(p, q);
        }
        int s = Integer.compare(stage(x[1]), stage(y[1]));
        return s != 0 ? s : Long.compare(num(x[1]), num(y[1]));
    }
    private static String[] split(String v) {
        v = v.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        int dash = v.indexOf('-');
        return dash < 0 ? new String[] {v, ""} : new String[] {v.substring(0, dash), v.substring(dash + 1).toLowerCase(Locale.ROOT)};
    }
    private static long num(String s) { try { return Long.parseLong(s.replaceAll("[^0-9]", "")); } catch (Exception e) { return 0; } }
    private static int stage(String s) {
        if (s.isEmpty()) return 5;
        if (s.startsWith("rc")) return 4;
        if (s.startsWith("beta")) return 3;
        if (s.startsWith("alpha")) return 2;
        if (s.startsWith("test")) return 1;
        return 0;
    }

    /** Whether beta versions are offered: the player's choice, else only to one who has a beta installed. */
    static final String CHANNEL = "update_channel";
    static boolean betas(Properties app, String installed) {
        String c = app.getProperty(CHANNEL, "");
        return c.isEmpty() ? installed.contains("-") : c.equals("beta");
    }
    /** The newest release in GitHub's list (its JSON) that has this app's file; without betas, only stable ones. Null: none. */
    static Release pick(String json, boolean betas) {
        Release best = null;
        for (Object x : MiniJson.array(MiniJson.parse(json))) {
            Map<String, Object> o = MiniJson.object(x);
            if (Boolean.TRUE.equals(o.get("draft"))) continue;
            Release rel = new Release();
            rel.tag = MiniJson.text(o, "tag_name");
            rel.versionName = rel.tag.startsWith("v") ? rel.tag.substring(1) : rel.tag;
            rel.pre = Boolean.TRUE.equals(o.get("prerelease"));
            if (!betas && (rel.pre || rel.versionName.contains("-"))) continue;
            rel.name = MiniJson.text(o, "name").isEmpty() ? rel.tag : MiniJson.text(o, "name");
            rel.notes = MiniJson.text(o, "body");
            rel.url = MiniJson.text(o, "html_url").startsWith(PAGE + "/") ? MiniJson.text(o, "html_url") : PAGE;
            List<Object> assets = MiniJson.array(o.get("assets"));
            for (Object y : assets) {
                Map<String, Object> a = MiniJson.object(y);
                String n = MiniJson.text(a, "name"), u = MiniJson.text(a, "browser_download_url");
                if (!u.startsWith(DOWNLOADS) || !n.matches("[A-Za-z0-9._-]+")) continue; // only this repository's own release files
                if (n.endsWith(".apk")) {
                    if (rel.apkUrl != null && !n.equals("CTR-NF-Android-" + rel.versionName + ".apk")) continue; // the one with the release's own name, should there be others beside it
                    rel.apkName = n; rel.apkUrl = u; rel.apkSize = MiniJson.number(a, "size", -1);
                    String d = MiniJson.text(a, "digest");
                    rel.sha256 = d.matches("sha256:[0-9a-f]{64}") ? d.substring(7) : null;
                }
                else if (n.equals("SHA256SUMS.txt")) rel.sumsUrl = u;
                else if (n.equals("update.json")) rel.infoUrl = u;
            }
            if (rel.apkUrl == null) continue; // a release without an app file is not an update
            if (best == null || compare(rel.versionName, best.versionName) > 0) best = rel;
        }
        return best;
    }

    /** The newest release and whether it is newer than this app. Never throws: a failure is in Result.error. */
    static Result check(Context c) {
        Result r = new Result();
        try {
            // the releases found below are the first edition's: another app
            if (OnlineStart.edition(c)) throw new Exception(L.t("هذه النسخة لم تُنشر بعد، فلا تحديثات لها من هنا.", "This edition is not published yet, so there are no updates for it here."));
            if (!online(c)) { r.offline = true; throw new Exception(L.t("لا اتصال بالإنترنت.", "No internet connection.")); }
            String list;
            try { list = text(API, 4 << 20); }
            catch (java.io.IOException e) { throw Net.plain(e); }
            Release best = pick(list, betas(Mods.load(Launcher.appState(c)), installedName(c)));
            if (best == null) throw new Exception(L.t("لا توجد إصدارات منشورة فيها ملف APK.", "No published release has an APK."));
            if (best.infoUrl != null) try { // optional: exact versionCode, minimum Android, checksum
                Map<String, Object> j = MiniJson.object(MiniJson.parse(text(best.infoUrl, 65536)));
                best.versionCode = MiniJson.number(j, "versionCode", -1);
                best.minSdk = (int) MiniJson.number(j, "minSdk", 0);
                String sha = MiniJson.text(j, "sha256");
                if (sha.matches("[0-9a-f]{64}")) best.sha256 = sha;
                if (!MiniJson.text(j, "versionName").isEmpty()) best.versionName = MiniJson.text(j, "versionName");
            } catch (Exception ignored) { }
            r.latest = best;
            long mine = installedCode(c);
            r.newer = best.versionCode > 0 ? best.versionCode > mine : compare(best.versionName, installedName(c)) > 0;
        } catch (Exception e) {
            r.error = e.getMessage() == null ? String.valueOf(e) : e.getMessage();
        }
        last = r;
        return r;
    }

    interface Progress { void at(long done, long total); }

    /** Downloads and checks the release's APK; returns the checked file. Throws with a sentence for the user. */
    static File download(Context c, Release rel, Progress p, AtomicBoolean cancel) throws Exception {
        File dir = new File(c.getExternalCacheDir() != null ? c.getExternalCacheDir() : c.getCacheDir(), "update");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception(L.t("لا يمكن إنشاء مجلد التنزيل.", "Cannot create the download folder."));
        for (File old : dir.listFiles() == null ? new File[0] : dir.listFiles()) old.delete();
        long need = (rel.apkSize > 0 ? rel.apkSize : 64L << 20) * 2 + (32L << 20);
        if (dir.getUsableSpace() < need) throw new Exception(L.t("المساحة غير كافية: يلزم نحو ", "Not enough storage: about ") + (need >> 20) + L.t(" MB فارغة.", " MB free is needed."));
        if (rel.minSdk > Build.VERSION.SDK_INT) throw new Exception(L.t("هذا الإصدار يحتاج Android API ", "This version needs Android API ") + rel.minSdk + L.t("، وهاتفك ", "; this phone has ") + Build.VERSION.SDK_INT + ".");
        String sha = rel.sha256;
        if (sha == null && rel.sumsUrl != null) {
            String sums;
            try { sums = text(rel.sumsUrl, 65536); } catch (java.io.IOException e) { throw Net.plain(e); }
            for (String line : sums.split("\n")) {
                String[] w = line.trim().split("\\s+\\*?");
                if (w.length >= 2 && w[1].equals(rel.apkName) && w[0].matches("[0-9a-fA-F]{64}")) sha = w[0].toLowerCase(Locale.ROOT);
            }
        }
        File part = new File(dir, rel.apkName + ".part"), apk = new File(dir, rel.apkName);
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        long done = 0, total = rel.apkSize;
        HttpURLConnection h;
        try {
            h = Net.tries(3, 1500, cancel, () -> {
                HttpURLConnection x = open(rel.apkUrl, 15000);
                try { x.getResponseCode(); return x; } catch (java.io.IOException e) { x.disconnect(); throw e; }
            });
        } catch (java.io.IOException e) { throw cancel.get() ? new Exception(L.t("أُلغي التنزيل.", "Download cancelled.")) : Net.plain(e); }
        try {
            int code = h.getResponseCode();
            if (code != 200) throw new Exception(L.t("فشل التنزيل (HTTP ", "Download failed (HTTP ") + code + ").");
            if (total <= 0) total = h.getContentLengthLong();
            try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] b = new byte[65536];
                long shown = 0;
                for (int n; (n = in.read(b)) > 0; ) {
                    if (cancel.get()) throw new InterruptedException();
                    out.write(b, 0, n);
                    md.update(b, 0, n);
                    done += n;
                    if (done - shown >= 256 << 10) { shown = done; p.at(done, total); }
                }
            }
        } catch (InterruptedException e) {
            part.delete();
            throw new Exception(L.t("أُلغي التنزيل.", "Download cancelled."));
        } catch (java.io.IOException e) {
            part.delete();
            throw new Exception(L.t("انقطع التنزيل: ", "The download broke off: ") + e.getMessage());
        } finally { h.disconnect(); }
        p.at(done, total);
        if (total > 0 && done != total) { part.delete(); throw new Exception(L.t("الملف ناقص (", "The file is incomplete (") + done + " / " + total + ")."); }
        StringBuilder got = new StringBuilder();
        for (byte x : md.digest()) got.append(String.format("%02x", x));
        if (sha != null && !sha.equals(got.toString())) {
            part.delete();
            throw new Exception(L.t("بصمة SHA-256 لا تطابق المنشورة: الملف تالف أو ليس الأصلي. لم يُثبَّت.", "The SHA-256 does not match the published one: the file is damaged or not the original. Not installed."));
        }
        if (!part.renameTo(apk)) throw new Exception(L.t("لا يمكن حفظ الملف.", "Cannot keep the file."));
        verify(c, apk);
        checkedSha = sha == null ? null : got.toString();
        return apk;
    }
    /** At start: a downloaded update is removed only once it is no longer needed, that is when the installed app is
     *  already that version or newer (the install succeeded, or a newer one came in another way). An update that was
     *  downloaded but not installed (cancelled at Android's confirmation) is kept, so it can still be installed later.
     *  Unfinished downloads (.part) and files that are not a readable package of this app are removed. */
    static void cleanup(Context c) {
        File dir = new File(c.getExternalCacheDir() != null ? c.getExternalCacheDir() : c.getCacheDir(), "update");
        File[] old = dir.listFiles();
        if (old == null) return;
        PackageManager pm = c.getPackageManager();
        long installed;
        try { installed = pm.getPackageInfo(c.getPackageName(), 0).getLongVersionCode(); } catch (Exception e) { return; }
        for (File f : old) {
            if (!f.getName().endsWith(".apk")) { f.delete(); continue; }
            android.content.pm.PackageInfo a = pm.getPackageArchiveInfo(f.getPath(), 0);
            if (a == null || !c.getPackageName().equals(a.packageName) || a.getLongVersionCode() <= installed) f.delete();
        }
    }
    /** This release's file, downloaded earlier and not installed yet, checked again; null: none. */
    static File kept(Context c, Release rel) {
        File f = new File(new File(c.getExternalCacheDir() != null ? c.getExternalCacheDir() : c.getCacheDir(), "update"), rel.apkName);
        if (!f.isFile() || rel.apkSize > 0 && f.length() != rel.apkSize) return null;
        try {
            if (rel.sha256 != null && !rel.sha256.equals(Importer.sha256(f))) return null;
            verify(c, f);
            return f;
        } catch (Exception e) { return null; }
    }
    /** The SHA-256 the last download was checked against (null: the release published none). */
    static volatile String checkedSha;

    /** Same package, newer version, this Android, and signed by the installed app's key or one rotated from it. */
    static void verify(Context c, File apk) throws Exception {
        PackageManager pm = c.getPackageManager();
        int flags = PackageManager.GET_SIGNING_CERTIFICATES;
        PackageInfo a = pm.getPackageArchiveInfo(apk.getPath(), flags);
        if (a == null) { apk.delete(); throw new Exception(L.t("الملف ليس حزمة APK صالحة.", "The file is not a valid APK.")); }
        if (!c.getPackageName().equals(a.packageName)) { apk.delete(); throw new Exception(L.t("الحزمة لتطبيق آخر (", "The package is another app (") + a.packageName + ")."); }
        PackageInfo me = pm.getPackageInfo(c.getPackageName(), flags);
        if (a.getLongVersionCode() <= me.getLongVersionCode()) {
            apk.delete();
            throw new Exception(L.t("الإصدار المنزَّل ليس أحدث من المثبت (", "The downloaded version is not newer than the installed one (") + a.versionName + " ≤ " + me.versionName + L.t("). لا يُثبَّت إصدار أقدم كتحديث.", "). An older version is not installed as an update."));
        }
        if (a.applicationInfo != null && a.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT) {
            apk.delete();
            throw new Exception(L.t("الإصدار يحتاج Android أحدث (API ", "The version needs a newer Android (API ") + a.applicationInfo.minSdkVersion + ").");
        }
        if (a.signingInfo == null || me.signingInfo == null) { apk.delete(); throw new Exception(L.t("تعذرت قراءة توقيع الحزمة.", "The package's signature cannot be read.")); }
        Signature[] mine = me.signingInfo.getApkContentsSigners();
        Signature[] theirs = a.signingInfo.hasPastSigningCertificates() ? a.signingInfo.getSigningCertificateHistory() : a.signingInfo.getApkContentsSigners();
        boolean ok = false;
        for (Signature s : mine) for (Signature t : theirs) ok |= s.equals(t);
        if (!ok) {
            apk.delete();
            throw new Exception(L.t("توقيع الحزمة يختلف عن توقيع التطبيق المثبت: Android يرفض تثبيتها فوقه، وقد لا تكون من المشروع. لم تُثبَّت.",
                "The package's signature differs from the installed app's: Android would refuse it over this app, and it may not come from the project. Not installed."));
        }
    }

    /** Android's own installer: it asks the user to confirm. Copies the file: not on the UI thread. False when the user must first allow this app to install apps. */
    static boolean install(Context c, File apk) throws Exception {
        PackageManager pm = c.getPackageManager();
        if (!pm.canRequestPackageInstalls()) return false;
        PackageInstaller pi = pm.getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(c.getPackageName());
        sp.setSize(apk.length());
        // Android shows its own confirmation for every update, also now that this app installed the current version
        // (without this, Android 12+ may let the installer of record update without asking).
        if (android.os.Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id = pi.createSession(sp);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("app.apk", 0, apk.length())) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                s.fsync(out);
            }
            Intent status = new Intent(STATUS_ACTION).setPackage(c.getPackageName());
            PendingIntent pend = PendingIntent.getBroadcast(c, id, status, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            s.commit(pend.getIntentSender());
        }
        return true;
    }

    /** The release notes as plain text: Markdown marks taken out, the language of the app first when both are there. */
    static String plainNotes(String md) {
        int rtl = md.indexOf("<div dir=\"rtl\">"); // release notes: English first, then Arabic in an RTL block
        if (rtl > 0) md = L.en() ? md.substring(0, rtl) : md.substring(rtl);
        String t = md.replaceAll("(?m)^>\\s?.*$", "").replaceAll("(?m)^\\|.*$", "").replaceAll("(?m)^---+\\s*$", "").replaceAll("(?s)<[^>]+>", "").replaceAll("\\*\\*|`", "").replaceAll("(?m)^#+\\s*", "")
            .replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1").replaceAll("\r", "").replaceAll("\n{3,}", "\n\n");
        return t.length() > 4000 ? t.substring(0, 4000) + "…" : t.trim();
    }
}
