package dev.ctrnf.testapp;

import java.util.Properties;

/** Which release is offered as an update (Updater.pick, compare, betas). Made-up release lists; nothing is asked of GitHub.
 *  Run: tests/launcher/run.sh */
public class UpdaterTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final String AT = "https://github.com/" + Updater.REPO + "/releases/download/", SHA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    static String asset(String tag, String name) { return "{\"name\":\"" + name + "\",\"size\":1000,\"digest\":\"sha256:" + SHA + "\",\"browser_download_url\":\"" + AT + tag + "/" + name + "\"}"; }
    static String release(String tag, boolean pre, String... assets) {
        return "{\"tag_name\":\"" + tag + "\",\"name\":\"R " + tag + "\",\"draft\":false,\"prerelease\":" + pre + ",\"html_url\":\"" + Updater.PAGE + "/tag/" + tag + "\",\"body\":\"notes\",\"assets\":[" + String.join(",", assets) + "]}";
    }
    static String app(String tag, boolean pre) { return release(tag, pre, asset(tag, "CTR-NF-Android-" + tag.substring(1) + ".apk"), asset(tag, "SHA256SUMS.txt"), asset(tag, "update.json")); }
    static String pick(boolean betas, String... releases) { Updater.Release r = Updater.pick("[" + String.join(",", releases) + "]", betas); return r == null ? null : r.versionName; }

    public static void main(String[] args) {
        String[] up = {"0.7-beta", "0.9.6-beta", "0.9.10-beta", "1.0", "1.1.0", "1.2.0-test1", "1.2.0-alpha", "1.2.0-beta.1", "1.2.0-beta.4", "1.2.0-beta.5", "1.2.0-beta.10", "1.2.0-rc1", "1.2.0-rc2", "1.2.0", "1.2.1-beta.1", "1.10.0"};
        for (int i = 0; i < up.length; ++i) for (int k = 0; k < up.length; ++k)
            check(Integer.signum(Updater.compare(up[i], up[k])) == Integer.compare(i, k), up[i] + " against " + up[k]);
        check(Updater.compare("v1.2.0", "1.2") == 0, "a v, and a missing zero");

        String s12 = app("v1.2.0", false), b4 = app("v1.2.0-beta.4", true), b5 = app("v1.2.0-beta.5", true), next = app("v1.3.0-beta.1", true), s11 = app("v1.1.0", false);
        check("1.2.0".equals(pick(false, next, s12, b5, s11)), "stable: a newer beta is not offered");
        check("1.3.0-beta.1".equals(pick(true, s11, b4, s12, next, b5)), "beta: the newest of all, in whatever order");
        check("1.2.0-beta.5".equals(pick(true, b4, b5, s11)) && "1.2.0-beta.5".equals(pick(true, b5, b4, s11)), "beta.5 over beta.4");
        check("1.2.0".equals(pick(true, b5, s12)), "beta: the stable version that follows it is offered");
        check(pick(false, next) == null && pick(false) == null, "no stable release: none");
        check("1.1.0".equals(pick(false, app("v1.3.0-beta.2", false), s11)), "a beta whose release was not marked as one");
        check("1.1.0".equals(pick(true, app("v2.0.0", false).replace("\"draft\":false", "\"draft\":true"), s11)), "not a draft");
        check("1.1.0".equals(pick(true, release("v2.0.0", false, asset("v2.0.0", "source.zip")), s11)), "nor a release without an app");
        check("1.1.0".equals(pick(true, app("v2.0.0", false).replace(AT, "https://github.com/someone/else/releases/download/"), s11)), "nor files of another repository");
        check("1.1.0".equals(pick(true, release("v2.0.0", false, asset("v2.0.0", "../x.apk")), s11)), "nor a file name with a path in it");

        for (String[] order : new String[][] {{"CTR-NF-Android-2.0.0.apk", "tools-debug.apk"}, {"tools-debug.apk", "CTR-NF-Android-2.0.0.apk"}, {"a.apk", "CTR-NF-Android-2.0.0.apk", "z.apk"}}) {
            String[] as = new String[order.length];
            for (int i = 0; i < as.length; ++i) as[i] = asset("v2.0.0", order[i]);
            check(Updater.pick("[" + release("v2.0.0", false, as) + "]", false).apkName.equals("CTR-NF-Android-2.0.0.apk"), "the release's own app among " + String.join(", ", order));
        }
        Updater.Release r = Updater.pick("[" + s12 + "]", false);
        check(r.apkSize == 1000 && SHA.equals(r.sha256) && r.sumsUrl.endsWith("/SHA256SUMS.txt") && r.infoUrl.endsWith("/update.json") && r.name.equals("R v1.2.0") && r.notes.equals("notes") && r.url.equals(Updater.PAGE + "/tag/v1.2.0") && !r.pre, "what is read of a release");
        r = Updater.pick("[" + s12.replace("sha256:" + SHA, "").replace(Updater.PAGE + "/tag", "https://example.com") + "]", false);
        check(r.sha256 == null && r.url.equals(Updater.PAGE), "no fingerprint published; a page elsewhere is not opened");
        boolean bad = false;
        try { Updater.pick("{\"message\":\"x\"", false); } catch (RuntimeException e) { bad = true; }
        check(bad, "a damaged answer is an error, not \"no update\"");

        Properties p = new Properties();
        check(!Updater.betas(p, "1.2.0") && Updater.betas(p, "1.3.0-beta.1"), "without a choice: the kind that is installed");
        p.setProperty(Updater.CHANNEL, "beta"); check(Updater.betas(p, "1.2.0"), "betas chosen");
        p.setProperty(Updater.CHANNEL, "stable"); check(!Updater.betas(p, "1.3.0-beta.1"), "stable chosen on a beta");
        System.out.println("UpdaterTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
