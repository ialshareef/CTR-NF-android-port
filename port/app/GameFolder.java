package dev.ctrnf.testapp;

import android.content.ContentResolver;
import android.content.Context;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** The game played from where the player keeps it: a folder chosen with the system's picker, read in place, never
 *  copied, never written (the grant is read only).
 *
 *  Kept in settings/app.properties: game_source=folder, folder_tree (the picked tree's URI, with a persisted read
 *  grant), folder_doc (the game folder's document in that tree), folder_where (where it is, for the screen),
 *  folder_title, folder_version, folder_name (from its param.sfo), folder_sha (the executable's SHA-256) and
 *  folder_sha_key (the executable's size and time when it was computed).
 *
 *  Before each start (Launcher, on a thread) the folder is checked and listed: index() writes the loader's index
 *  (cache/app0/index: type, size, time, path) and the documents of the files (cache/app0/docs), which Broker uses
 *  to open a file the loader asks for (runtime_broker.h). */
final class GameFolder {
    static final String SOURCE = "folder";

    /** The registered folder game, or null. */
    static final class Reg {
        Uri tree; String doc, where, title, version, name, sha, shaKey, was;
    }
    static Reg get(Properties app) {
        if (!SOURCE.equals(app.getProperty("game_source", ""))) return null;
        String t = app.getProperty("folder_tree", ""), d = app.getProperty("folder_doc", "");
        if (t.isEmpty() || d.isEmpty()) return null;
        Reg r = new Reg();
        r.tree = Uri.parse(t); r.doc = d;
        r.where = app.getProperty("folder_where", "");
        r.title = app.getProperty("folder_title", ""); r.version = app.getProperty("folder_version", "");
        r.name = app.getProperty("folder_name", "");
        r.sha = app.getProperty("folder_sha", ""); r.shaKey = app.getProperty("folder_sha_key", "");
        return r;
    }
    static Reg get(Context c) { return get(Mods.load(Launcher.appState(c))); }

    /** Registers a game found in a picked tree as the one to play. Nothing is copied. The folder is also kept as its
     *  edition's folder (remember), so the player can go back to it later without picking it again. */
    static void register(Context c, Uri tree, Importer.Found f) throws Exception {
        Properties app = Mods.load(Launcher.appState(c));
        migrate(app);
        String old = app.getProperty("folder_tree", "");
        app.setProperty("game_source", SOURCE);
        app.setProperty("folder_tree", tree.toString());
        app.setProperty("folder_doc", f.id);
        app.setProperty("folder_where", describe(tree, f.path));
        app.setProperty("folder_title", f.title);
        app.setProperty("folder_version", f.version);
        app.setProperty("folder_name", f.name);
        app.remove("folder_sha"); app.remove("folder_sha_key");
        String replaced = remember(app, f.title, tree.toString(), f.id, describe(tree, f.path), f.version, f.name);
        Mods.store(Launcher.appState(c), app);
        releaseUnused(c, app, old);
        releaseUnused(c, app, replaced);
    }

    // ---- one folder per edition (CUSA13795 USA, CUSA14876 Europe) ----
    // Kept in settings/app.properties as edition_<TITLE>_tree, _doc, _where, _version, _name. The edition is the
    // TITLE_ID read from the folder's own param.sfo when it was registered (and checked against the executable's
    // fingerprint at each start), never the folder's name: a folder called "EU" holding the USA files is the USA
    // folder. The active game (folder_*) is always a copy of one of these, or the internal copy.

    static final String[] EDITIONS = {GameInfo.USA, GameInfo.EUROPE};
    private static final String[] SLOT_KEYS = {"tree", "doc", "where", "version", "name"};
    private static String key(String title, String k) { return "edition_" + title + "_" + k; }

    /** A remembered edition folder: tree URI, document, place, version, name (strings only: testable off Android). */
    static final class Slot {
        final String title, tree, doc, where, version, name;
        Slot(String title, String tree, String doc, String where, String version, String name) {
            this.title = title; this.tree = tree; this.doc = doc; this.where = where; this.version = version; this.name = name;
        }
    }
    static boolean known(String title) { return GameInfo.USA.equals(title) || GameInfo.EUROPE.equals(title); }
    static Slot slot(Properties app, String title) {
        String t = app.getProperty(key(title, "tree"), ""), d = app.getProperty(key(title, "doc"), "");
        if (t.isEmpty() || d.isEmpty()) return null;
        return new Slot(title, t, d, app.getProperty(key(title, "where"), ""), app.getProperty(key(title, "version"), ""), app.getProperty(key(title, "name"), ""));
    }
    /** Keeps a folder as its edition's. Returns the tree it replaced (another place for the same edition), or "". */
    static String remember(Properties app, String title, String tree, String doc, String where, String version, String name) {
        if (!known(title)) return ""; // only the two editions have slots; other titles are refused before this anyway
        Slot was = slot(app, title);
        app.setProperty(key(title, "tree"), tree); app.setProperty(key(title, "doc"), doc); app.setProperty(key(title, "where"), where);
        app.setProperty(key(title, "version"), version); app.setProperty(key(title, "name"), name);
        return was != null && !was.tree.equals(tree) ? was.tree : "";
    }
    /** Settings from before edition folders: the registered folder becomes its edition's folder (bookkeeping only:
     *  nothing is moved, nothing is released, the active game stays as it was). Returns whether anything changed. */
    static boolean migrate(Properties app) {
        if (!registered(app)) return false;
        String title = app.getProperty("folder_title", "");
        if (!known(title) || slot(app, title) != null) return false;
        remember(app, title, app.getProperty("folder_tree", ""), app.getProperty("folder_doc", ""), app.getProperty("folder_where", ""),
                 app.getProperty("folder_version", ""), app.getProperty("folder_name", ""));
        return true;
    }
    /** Whether a tree is still needed: the active folder, an edition folder or a copy in progress reads from it. */
    static boolean inUse(Properties app, String tree) {
        if (tree.isEmpty()) return false;
        if (tree.equals(app.getProperty("folder_tree", "")) || tree.equals(app.getProperty("import_uri", ""))) return true;
        for (String e : EDITIONS) { Slot s = slot(app, e); if (s != null && s.tree.equals(tree)) return true; }
        return false;
    }
    static void releaseUnused(Context c, Properties app, String tree) {
        if (!tree.isEmpty() && !inUse(app, tree)) release(c, Uri.parse(tree));
    }
    /** Makes an edition's remembered folder the game to play. Its identity is checked again before each start
     *  (refreshIdentity and the fingerprint, Launcher.prepareFolder), so a folder whose files changed is never
     *  played as the edition it used to be. */
    static void useEdition(Context c, String title) throws Exception {
        Properties app = Mods.load(Launcher.appState(c));
        Slot s = slot(app, title);
        if (s == null) throw new IllegalStateException(L.t("لا يوجد مجلد محفوظ لهذه النسخة", "No folder is kept for this edition"));
        activate(app, s);
        Mods.store(Launcher.appState(c), app);
    }
    static void activate(Properties app, Slot s) {
        boolean same = s.tree.equals(app.getProperty("folder_tree", "")) && s.doc.equals(app.getProperty("folder_doc", ""));
        app.setProperty("game_source", SOURCE);
        app.setProperty("folder_tree", s.tree); app.setProperty("folder_doc", s.doc); app.setProperty("folder_where", s.where);
        app.setProperty("folder_title", s.title); app.setProperty("folder_version", s.version); app.setProperty("folder_name", s.name);
        if (!same) { app.remove("folder_sha"); app.remove("folder_sha_key"); } // the fingerprint is computed again for another folder
    }
    /** The recommended place for the editions (a suggestion: any folder works, since the files decide the edition). */
    static String recommended(String title) { return "game/CTR-Port/" + (GameInfo.EUROPE.equals(title) ? "EU" : "US"); }

    /** The SHA-256 of a document (the executable, to check an edition before it is registered). */
    static String sha(Context c, Uri tree, String doc) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        byte[] b = new byte[1 << 20];
        try (InputStream in = c.getContentResolver().openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, doc))) {
            for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
        }
        StringBuilder x = new StringBuilder();
        for (byte v : d.digest()) x.append(String.format("%02x", v));
        return x.toString();
    }
    /** Which edition a found game is, from its param.sfo, confirmed by its executable when the fingerprint is a known
     *  one: null when it is a known edition at 01.21 whose files agree, else why not (for the screen). */
    static String editionProblem(String title, String version, String ebootSha) {
        if (!known(title)) return L.t("ليست نسخة CTR Nitro-Fueled معروفة: ", "Not a known CTR Nitro-Fueled edition: ") + (title.isEmpty() ? "?" : title);
        if (!"01.21".equals(version)) return L.t("الإصدار ", "Version ") + version + L.t(" غير مدعوم: يلزم 01.21", " is not supported: 01.21 is needed");
        if (GameInfo.editionMismatch(title, ebootSha))
            return L.t("ملف التشغيل لنسخة أخرى غير التي يذكرها param.sfo (ملفات مختلطة)", "The executable belongs to another edition than param.sfo says (mixed files)");
        return null;
    }
    /** Gives back the read grant of a folder no longer used (Android keeps a limited number per app). */
    static void release(Context c, Uri tree) {
        try { c.getContentResolver().releasePersistableUriPermission(tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Exception ignored) { }
    }
    /** Plays from a copy in the app's folder instead (the folder registration stays, to go back to it). */
    static void useInternal(Context c, String gameDir) throws Exception {
        Properties app = Mods.load(Launcher.appState(c));
        app.setProperty("game_source", "internal");
        app.setProperty("game_dir", gameDir);
        Mods.store(Launcher.appState(c), app);
    }
    static void useFolder(Context c) throws Exception {
        Properties app = Mods.load(Launcher.appState(c));
        app.setProperty("game_source", SOURCE);
        Mods.store(Launcher.appState(c), app);
    }
    static boolean registered(Properties app) { return !app.getProperty("folder_tree", "").isEmpty() && !app.getProperty("folder_doc", "").isEmpty(); }

    /** "Download/CTR" from a tree like primary:Download and a path below it, for the screen only. */
    static String describe(Uri tree, String below) {
        String id = DocumentsContract.getTreeDocumentId(tree);
        int colon = id.indexOf(':');
        String base = colon >= 0 ? id.substring(colon + 1) : id;
        String vol = colon >= 0 ? id.substring(0, colon) : "";
        String path = base.isEmpty() ? below : below.isEmpty() ? base : base + "/" + below;
        return (vol.equals("primary") || vol.isEmpty() ? "" : vol + ": ") + (path.isEmpty() ? "/" : path);
    }

    // ---- checks ----

    /** Whether the read grant for the tree is still held. */
    static boolean granted(Context c, Uri tree) {
        for (UriPermission p : c.getContentResolver().getPersistedUriPermissions())
            if (p.getUri().equals(tree) && p.isReadPermission()) return true;
        return false;
    }
    /** "" when the folder can be read, else why not (for the screen). Queries the provider: not on the UI thread
     *  in a loop (each call is a few milliseconds). */
    static String problem(Context c, Reg r) {
        if (!granted(c, r.tree)) return L.t("فُقد إذن قراءة مجلد اللعبة", "Permission to read the game folder was lost");
        for (GameLayers.Layer l : GameLayers.of(r.doc)) try (Cursor q = c.getContentResolver().query(DocumentsContract.buildDocumentUriUsingTree(r.tree, l.doc),
                new String[] {Document.COLUMN_DOCUMENT_ID}, null, null, null)) {
            if (q == null || !q.moveToFirst()) return L.t("مجلد اللعبة لم يعد في مكانه (نُقل أو حُذف)", "The game folder is no longer there (moved or deleted)");
        } catch (SecurityException e) {
            return L.t("فُقد إذن قراءة مجلد اللعبة", "Permission to read the game folder was lost");
        } catch (Exception e) { // the provider's own errors: the folder (or its card) is not reachable
            return L.t("مجلد اللعبة لم يعد في مكانه (نُقل أو حُذف) أو لا يمكن الوصول إليه", "The game folder is no longer there (moved or deleted) or cannot be reached");
        }
        return "";
    }

    /** Set by the start screen: called, not on the UI thread, when the folder turns out not to be as problemCached last said. */
    static volatile Runnable changed;
    private static final java.util.concurrent.atomic.AtomicBoolean asking = new java.util.concurrent.atomic.AtomicBoolean();
    private static volatile String cachedProblem;
    private static volatile long cachedAt;
    private static volatile String cachedFor = "";
    /** problem(), remembered for 5 s (the start screen is rebuilt often). The UI thread never waits for the folder's provider (a
     *  memory card can take seconds): it gets the last answer, "" before the first, and `changed` is called if a new one differs. PLAY
     *  asks again before the game starts. */
    static String problemCached(Context c, Reg r) {
        long now = android.os.SystemClock.uptimeMillis();
        String key = r.tree + "|" + r.doc;
        if (cachedProblem != null && key.equals(cachedFor) && now - cachedAt < 5000) return cachedProblem;
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            String last = cachedProblem != null && key.equals(cachedFor) ? cachedProblem : "";
            if (asking.compareAndSet(false, true)) new Thread(() -> {
                String is;
                boolean other = false;
                try { is = ask(c, r, key); other = is.isEmpty() && identify(c); } finally { asking.set(false); }
                Runnable tell = changed;
                if ((other || !is.equals(last)) && tell != null) tell.run();
            }, "game-folder").start();
            return last;
        }
        return ask(c, r, key);
    }
    private static String ask(Context c, Reg r, String key) {
        String is = problem(c, r);
        cachedFor = key; cachedAt = android.os.SystemClock.uptimeMillis(); cachedProblem = is;
        return is;
    }
    static void forget() { cachedProblem = null; }
    /** The folder turned out to hold another edition or version: the start screen says so once. */
    static volatile boolean editionNews;
    /** Reads again which edition the folder in use holds (its param.sfo, then its executable), and whether that is news. The
     *  files may have been replaced by the other edition's since the folder was chosen; a page that went on naming the old one
     *  could not even be left: with the new executable's fingerprint the files looked mixed, and PLAY, which read them again,
     *  was off. */
    private static boolean identify(Context c) {
        try {
            Reg r = get(c);
            if (r == null) return false;
            String said = refreshIdentity(c, r), had = r.sha;
            boolean news = !sha(c, r).equals(had) || said != null;
            if (said != null) { Game.folderIdentityChange = said; editionNews = true; }
            return news;
        } catch (Exception unreadable) { return false; } // PLAY and Game setup say why
    }

    // ---- listing ----

    /** One entry of the game folder. */
    static final class Item {
        final String rel, doc; final boolean dir; final long size, mtime;
        Item(String rel, String doc, boolean dir, long size, long mtime) { this.rel = rel; this.doc = doc; this.dir = dir; this.size = size; this.mtime = mtime; }
    }
    static File indexDir(Context c) { File d = new File(c.getCacheDir(), "app0"); d.mkdirs(); return d; }
    static File indexFile(Context c) { return new File(indexDir(c), "index"); }
    static File docsFile(Context c) { return new File(indexDir(c), "docs"); }
    static File stampFile(Context c) { return new File(indexDir(c), "for"); }
    /** Which folder an index lists: its tree and its game folder. */
    static String stamp(Reg r) { return r.tree + "\t" + r.doc; }
    /** Whether the index on disk lists this folder (never serve one game's files for another). */
    static boolean indexFor(Context c, Reg r) {
        try {
            return indexFile(c).isFile() && docsFile(c).isFile()
                && stamp(r).equals(new String(java.nio.file.Files.readAllBytes(stampFile(c).toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) { return false; }
    }

    /** Lists the whole game folder (every file and folder below it), and writes the loader's index and the documents. */
    static List<Item> index(Context c, Reg r) throws Exception {
        List<Item> out = new ArrayList<>();
        for (GameLayers.Layer l : GameLayers.of(r.doc)) {
            if (!l.at.isEmpty()) out.add(new Item(l.at, l.doc, true, 0, 0));
            walk(c.getContentResolver(), r.tree, l.doc, l.at, out, 0);
        }
        out = over(out);
        File idx = new File(indexDir(c), "index.part"), docs = new File(indexDir(c), "docs.part");
        write(out, idx, docs);
        stampFile(c).delete(); // the stamp last: a half-written index is never taken for this folder
        if (!idx.renameTo(indexFile(c)) || !docs.renameTo(docsFile(c))) throw new IllegalStateException("index");
        java.nio.file.Files.write(stampFile(c).toPath(), stamp(r).getBytes(StandardCharsets.UTF_8));
        return out;
    }
    /** One entry for each place: of a file in two of the game's folders, the one of the higher folder (the update's). */
    static List<Item> over(List<Item> all) {
        Map<String, Item> m = new LinkedHashMap<>();
        for (Item i : all) m.put(i.rel, i);
        return new ArrayList<>(m.values());
    }
    /** Throws when the phone's storage is full: a list cut short would look like a game with files missing. */
    static void write(List<Item> items, File idx, File docs) throws java.io.IOException {
        try (java.io.Writer w = java.nio.file.Files.newBufferedWriter(idx.toPath(), StandardCharsets.UTF_8); java.io.Writer d = java.nio.file.Files.newBufferedWriter(docs.toPath(), StandardCharsets.UTF_8)) {
            for (Item i : items) {
                w.write((i.dir ? "D\t0\t" : "F\t" + i.size + "\t") + i.mtime + "\t" + i.rel + "\n");
                d.write(i.rel + "\t" + i.doc + "\n");
            }
        }
    }
    private static void walk(ContentResolver res, Uri tree, String id, String rel, List<Item> out, int depth) {
        if (depth > 24) throw new IllegalStateException(L.t("مجلدات متداخلة بعمق كبير جدًا", "folders nested too deep"));
        Uri u = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        try (Cursor q = res.query(u, new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
            if (q == null) throw new IllegalStateException(L.t("تعذرت قراءة المجلد", "The folder could not be read"));
            List<String[]> dirs = new ArrayList<>();
            while (q.moveToNext()) {
                String name = q.getString(1);
                if (!safeName(name)) continue;
                String p = rel.isEmpty() ? name : rel + "/" + name;
                boolean dir = Document.MIME_TYPE_DIR.equals(q.getString(2));
                out.add(new Item(p, q.getString(0), dir, q.isNull(3) ? 0 : q.getLong(3), q.isNull(4) ? 0 : q.getLong(4)));
                if (dir) dirs.add(new String[] {q.getString(0), p});
            }
            for (String[] d : dirs) walk(res, tree, d[0], d[1], out, depth + 1);
        }
    }
    /** A name the index can hold: no separators, no control characters, not "." or "..". */
    static boolean safeName(String n) {
        if (n == null || n.isEmpty() || n.equals(".") || n.equals("..") || n.indexOf('/') >= 0) return false;
        for (int i = 0; i < n.length(); ++i) if (n.charAt(i) < 0x20) return false;
        return true;
    }
    /** The documents of the files, from docs (for Broker). */
    static Map<String, String> docs(File f) throws Exception {
        Map<String, String> m = new LinkedHashMap<>();
        for (String line : java.nio.file.Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
            int t = line.indexOf('\t');
            if (t > 0) m.put(line.substring(0, t), line.substring(t + 1));
        }
        return m;
    }

    // ---- the identity ----

    /** The document of a child by name, or null. */
    static String child(Context c, Uri tree, String parent, String name) {
        try (Cursor q = c.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (q != null && q.moveToNext()) if (name.equals(q.getString(1))) return q.getString(0);
        }
        return null;
    }
    /** The document of a file of the game, or null. */
    static String find(Context c, Reg r, String path) throws Exception { return GameLayers.find(r.doc, path, (parent, name) -> child(c, r.tree, parent, name)); }
    /** The documents of a folder by name: one question to Android, where child() asks for the whole folder again each time
     *  (about a second for the game's archives), so work that opens many files keeps this. */
    static Map<String, String> documents(Context c, Uri tree, String parent) {
        Map<String, String> out = new java.util.HashMap<>();
        try (Cursor q = c.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (q != null && q.moveToNext()) out.putIfAbsent(q.getString(1), q.getString(0));
        }
        return out;
    }
    /** The names in a folder of the game (none when it cannot be read). */
    static List<String> children(Context c, Reg r, String folder) {
        List<String> out = new ArrayList<>();
        try {
            java.util.Set<String> seen = new java.util.LinkedHashSet<>();
            for (GameLayers.Layer l : GameLayers.of(r.doc)) {
                String in = l.at.isEmpty() ? child(c, r.tree, l.doc, folder) : l.at.equals(folder) ? l.doc : null;
                if (in != null) try (Cursor q = c.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(r.tree, in), new String[] {Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                while (q != null && q.moveToNext()) seen.add(q.getString(0));
                }
            }
            out.addAll(seen);
        } catch (RuntimeException unreachable) { out.clear(); }
        return out;
    }
    /** Reads the folder's param.sfo again: if the folder now holds another edition or version (files replaced in
     *  place), the registration follows the files, never the other way round. Returns what changed, or null. */
    static String refreshIdentity(Context c, Reg r) throws Exception {
        String sfo = find(c, r, "sce_sys/param.sfo");
        if (sfo == null) throw new IllegalStateException(L.t("ملف sce_sys/param.sfo غير موجود أو لا يُقرأ", "sce_sys/param.sfo is missing or unreadable"));
        byte[] b;
        try (InputStream in = c.getContentResolver().openInputStream(DocumentsContract.buildDocumentUriUsingTree(r.tree, sfo))) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0 && o.size() < (1 << 20); ) o.write(buf, 0, n);
            b = o.toByteArray();
        }
        Map<String, Object> p = GameInfo.readSfo(b);
        String title = String.valueOf(p.getOrDefault("TITLE_ID", "")), version = String.valueOf(p.getOrDefault("APP_VER", "")),
               name = String.valueOf(p.getOrDefault("TITLE", ""));
        if (title.equals(r.title) && version.equals(r.version)) return null;
        String was = r.title + " " + r.version;
        Properties app = Mods.load(Launcher.appState(c));
        if (!follow(app, r.tree.toString(), r.doc, title, version, name)) return null; // another folder was chosen meanwhile
        Mods.store(Launcher.appState(c), app);
        r.title = title; r.version = version; r.name = name; r.sha = ""; r.shaKey = "";
        return was + " → " + title + " " + version;
    }
    /** The registration follows the files of the folder in use: its param.sfo now says title and version. The folder also
     *  stops being the other edition's kept folder, and becomes its own edition's where none is kept (another folder kept for
     *  that edition stays: it is the player's). Bookkeeping only: no file, no save and no read grant is touched. False when
     *  this is not the folder in use any more. */
    static boolean follow(Properties app, String tree, String doc, String title, String version, String name) {
        if (!tree.equals(app.getProperty("folder_tree", "")) || !doc.equals(app.getProperty("folder_doc", ""))) return false;
        app.setProperty("folder_title", title); app.setProperty("folder_version", version); app.setProperty("folder_name", name);
        app.remove("folder_sha"); app.remove("folder_sha_key"); // computed again for the new executable
        for (String e : EDITIONS) {
            Slot s = slot(app, e);
            if (s != null && !e.equals(title) && s.tree.equals(tree) && s.doc.equals(doc)) for (String k : SLOT_KEYS) app.remove(key(e, k));
        }
        Slot own = known(title) ? slot(app, title) : null;
        if (known(title) && (own == null || own.tree.equals(tree) && own.doc.equals(doc)))
            remember(app, title, tree, doc, app.getProperty("folder_where", ""), version, name);
        return true;
    }

    // ---- the executable ----

    /** The executable's document and its "size time" key, or null. */
    static String[] eboot(Context c, Reg r) {
        List<GameLayers.Layer> layers = GameLayers.of(r.doc);
        for (int i = layers.size() - 1; i >= 0; --i) if (layers.get(i).at.isEmpty()) try (Cursor q = c.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(r.tree, layers.get(i).doc), new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
            while (q != null && q.moveToNext()) if ("eboot.bin".equals(q.getString(1))) return new String[] {q.getString(0), q.getLong(2) + " " + q.getLong(3)};
        } catch (Exception ignored) { }
        return null;
    }
    private static final java.util.concurrent.atomic.AtomicBoolean looking = new java.util.concurrent.atomic.AtomicBoolean();
    private static volatile long lookedAt = -5000;
    /** Asks at most every 5 s, not on the UI thread, whether the executable is still the one whose SHA-256 is kept;
     *  `changed` is called when it is not. */
    private static void look(Context c, Reg r) {
        if (android.os.SystemClock.uptimeMillis() - lookedAt < 5000 || !looking.compareAndSet(false, true)) return;
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                String is = sha(app, r);
                Runnable tell = changed;
                if (!is.equals(r.was) && tell != null) tell.run();
            } catch (Exception ignored) { // not reachable: problemCached says so
            } finally { lookedAt = android.os.SystemClock.uptimeMillis(); looking.set(false); }
        }, "game-executable").start();
    }
    /** The executable's SHA-256: kept with its size and time, computed again (about a second) when they change. The UI
     *  thread gets the one kept and never waits for the folder's provider (tens of milliseconds a question, several a
     *  page); PLAY asks again, on its own thread, before the game starts. */
    static String sha(Context c, Reg r) throws Exception {
        if (!r.sha.isEmpty() && android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) { r.was = r.sha; look(c, r); return r.sha; }
        String[] e = eboot(c, r);
        if (e == null) throw new IllegalStateException(L.t("ملف التشغيل eboot.bin غير موجود في مجلد اللعبة", "The game's eboot.bin is not in the game folder"));
        if (!r.sha.isEmpty() && e[1].equals(r.shaKey)) return r.sha;
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        byte[] b = new byte[1 << 20];
        try (InputStream in = c.getContentResolver().openInputStream(DocumentsContract.buildDocumentUriUsingTree(r.tree, e[0]))) {
            for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
        }
        StringBuilder x = new StringBuilder();
        for (byte v : d.digest()) x.append(String.format("%02x", v));
        Properties app = Mods.load(Launcher.appState(c));
        app.setProperty("folder_sha", x.toString());
        app.setProperty("folder_sha_key", e[1]);
        Mods.store(Launcher.appState(c), app);
        r.sha = x.toString(); r.shaKey = e[1];
        return r.sha;
    }
}
