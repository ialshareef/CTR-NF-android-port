package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Where the game and its boot files are, inside the app's external files folder (Android/data/dev.ctrnf.testapp/files).
 *  Plain java.io, no Android classes, so it is tested on a computer (tests/launcher/).
 *
 *  A game folder is any folder holding eboot.bin and sce_sys/param.sfo, found by name nowhere: the old fixed place
 *  files/game/ still comes first, then any folder up to three levels below files/ (game/ctrnf/, game-CUSA14876/, a
 *  folder pushed with its own name...), skipping the app's own folders. When there are several, the one chosen in the
 *  launcher (app.properties game_dir) is used; without a choice, files/game/ itself if it is a game; otherwise the
 *  launcher asks.
 *
 *  Boot files (OCTR's boot cache output) are looked for, in order, in boot-TITLE/ (one per edition) and boot/ (the
 *  layout of 0.7 and later). boot.json, written beside them by tools/prepare/prepare_android.py, names the executable
 *  they were made from; boot files made for another executable are never used. */
final class GameLocator {
    static final String[] BOOT_FILES = {"boot-linked.bin", "import_names.txt", "content.bin"};
    /** Folders of the app itself, never searched for a game. */
    static final Set<String> APP_FOLDERS = new HashSet<>(Arrays.asList("boot", "graphics", "graphics-CUSA14876", "mods", "mods-CUSA14876", "mods-adding", "mods-adding.old", "saves", "settings",
        "diagnostics", "drivers", "perf", "gpudump", "save-backups", "trials", "trial-backups", "updates", "import-staging", "preparing", "replaced"));
    static final int DEPTH = 3;

    /** One game folder found. */
    static final class Candidate {
        final File dir;
        final String rel, title, version;
        Candidate(File dir, String rel, String title, String version) { this.dir = dir; this.rel = rel; this.title = title; this.version = version; }
        @Override public String toString() { return rel + " (" + (title.isEmpty() ? "?" : title) + " " + version + ")"; }
    }

    /** The outcome: the game folder in use (null if none or undecided), why, and every folder found. */
    static final class Result {
        Candidate game;
        final List<Candidate> found = new ArrayList<>();
        /** "" (a game is in use), "none" (no game folder at all), "choose" (several, none chosen). */
        String state = "";
        File boot;
        /** "ok" (boot.json names this executable), "unchecked" (it names one, the executable's hash is not known yet),
         *  "unverified" (no boot.json: copied by hand), "missing" (not all three files), "other" (made for another executable). */
        String bootState = "missing";
        final List<String> bootMissing = new ArrayList<>();
    }

    /** A folder with eboot.bin and sce_sys/param.sfo, and not a copy still being made by the launcher (.ctrnf-importing). */
    static boolean isGame(File d) {
        return new File(d, "eboot.bin").isFile() && new File(d, "sce_sys/param.sfo").isFile() && !new File(d, ".ctrnf-importing").exists();
    }

    /** Every game folder under root, to DEPTH levels, nearest first; a game folder's own subfolders are not searched. */
    static List<Candidate> scan(File root) {
        List<Candidate> out = new ArrayList<>();
        walk(root, root, 0, out);
        out.sort((a, b) -> {
            int da = a.rel.split("/").length, db = b.rel.split("/").length;
            return da != db ? da - db : a.rel.compareTo(b.rel);
        });
        return out;
    }
    private static void walk(File root, File d, int depth, List<Candidate> out) {
        if (depth > 0 && isGame(d)) { out.add(candidate(root, d)); return; }
        if (depth >= DEPTH) return;
        File[] kids = d.listFiles(File::isDirectory);
        if (kids == null) return;
        Arrays.sort(kids);
        for (File k : kids) {
            String n = k.getName();
            if (depth == 0 && APP_FOLDERS.contains(n)) continue;
            if (n.startsWith(".") || n.startsWith("boot-") || n.startsWith("progress") || n.endsWith(".part")) continue;
            walk(root, k, depth + 1, out);
        }
    }
    static Candidate candidate(File root, File d) {
        String rel = root.toPath().relativize(d.toPath()).toString().replace('\\', '/');
        String title = "", version = "";
        try {
            Map<String, Object> p = GameInfo.readSfo(Files.readAllBytes(new File(d, "sce_sys/param.sfo").toPath()));
            title = String.valueOf(p.getOrDefault("TITLE_ID", ""));
            version = String.valueOf(p.getOrDefault("APP_VER", ""));
        } catch (Exception ignored) { }
        return new Candidate(d, rel, title, version);
    }

    /** chosen: the launcher's choice (a path relative to root, or ""). sha: the executable's SHA-256 if known ("" if not). */
    static Result locate(File root, String chosen, String sha) {
        Result r = new Result();
        r.found.addAll(scan(root));
        if (r.found.isEmpty()) { r.state = "none"; return r; }
        for (Candidate c : r.found) if (!chosen.isEmpty() && c.rel.equals(chosen)) r.game = c;
        if (r.game == null) for (Candidate c : r.found) if (c.rel.equals("game")) r.game = c;
        if (r.game == null && r.found.size() == 1) r.game = r.found.get(0);
        if (r.game == null) { r.state = "choose"; return r; }
        boot(root, r, sha);
        return r;
    }

    /** The boot folder for the game in use: boot-TITLE/ first, then boot/. A folder made for another executable, or a
     *  bare boot/ that cannot be paired with this game, is never used: then boot-TITLE/ is where the files are missing. */
    static void boot(File root, Result r, String sha) {
        List<File> places = new ArrayList<>();
        if (!r.game.title.isEmpty()) places.add(new File(root, "boot-" + r.game.title));
        places.add(new File(root, "boot"));
        File partial = null;
        boolean other = false;
        for (File b : places) {
            if (!b.isDirectory()) continue;
            String made = madeFor(b);
            if (made != null && !sha.isEmpty() && !made.equalsIgnoreCase(sha)) { other = true; continue; } // made from another executable
            // boot/ without boot.json says nothing of the edition: see legacyPair.
            if (made == null && b.getName().equals("boot") && !legacyPair(r)) continue;
            boolean all = true;
            for (String f : BOOT_FILES) all &= new File(b, f).isFile();
            if (!all) { if (partial == null) partial = b; continue; }
            r.boot = b;
            r.bootState = made == null ? "unverified" : sha.isEmpty() ? "unchecked" : "ok"; // a mismatch was skipped above
            return;
        }
        r.boot = partial != null ? partial : places.get(0);
        for (String f : BOOT_FILES) if (!new File(r.boot, f).isFile()) r.bootMissing.add(f);
        r.bootState = other && partial == null ? "other" : "missing";
    }

    /** A bare boot/ (no boot.json) is the layout of the versions that ran only the USA edition: it is paired only with
     *  a USA game (files/game, a sole game, or a picked folder), never with Europe, whose boot files must be its own
     *  boot-CUSA14876/ or carry a boot.json naming its executable. */
    static boolean legacyPair(Result r) {
        return GameInfo.USA.equals(r.game.title)
            && (r.game.rel.equals("game") || r.game.rel.startsWith("game/") || r.game.rel.equals("folder") || r.found.size() == 1);
    }

    /** The eboot_sha256 boot.json records, or null without one. */
    static String madeFor(File bootDir) {
        File j = new File(bootDir, "boot.json");
        if (!j.isFile()) return null;
        try {
            String s = new String(Files.readAllBytes(j.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"eboot_sha256\"\\s*:\\s*\"([0-9a-fA-F]{64})\"").matcher(s);
            return m.find() ? m.group(1) : null;
        } catch (Exception e) { return null; }
    }

    /** The launcher's choice, stored in app.properties as game_dir. */
    static String chosen(Properties app) { return app.getProperty("game_dir", ""); }
}
