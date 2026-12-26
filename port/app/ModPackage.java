package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

/** A mod made for OCTR's PC port ("OCTR Mod Package 2"), added from a ZIP file the player picked. The rules are those of
 *  OCTR's scripts/mod_format.py and mod_options.py, for the parts this app supports: files of the mod's own beside the
 *  game's (racers, tracks, sounds), entries of the game's archives replaced or changed in part, texts, and changes to the executable,
 *  all with options. Everything else is refused by name, never passed over. A ZIP file of archives alone, without a
 *  mod.json, is taken as a mod that only adds them.
 *
 *  Such a mod can put machine code into the game (its XML patches): the app says so before it is turned on. What is
 *  checked is that every write lands on exactly the code it was made for, and that every file is the one its list names.
 *
 *  Kept as mods/ID/mod.json (as it came) and mods/ID/data/SHA256, one file for each different content: no name from
 *  the package is ever used as a path. No Android classes: tested on a computer. */
final class ModPackage {
    /** In the mod.json made here for a ZIP file that has none, only archives (plain()). */
    private static final String PLAIN = "appPlainArchives";
    static final Set<String> SUPPORTED = Set.of("archive-assets", "game-files", "localized-strings", "xml-patches", "code-signatures", "variants", "mod-options");
    private static final Set<String> FIELDS = Set.of("schemaVersion", "id", "name", "version", "author", "description", "files", "requiresCapabilities",
        "compatibility", "requires", "conflicts", "operations", "patches", "settings", "environment", "constraints", "source", "variantSettings", "configuration",
        "variants", "operationSets", PLAIN);
    private static final String MARKER = "octr-mod.required", MARK = "OCTR Mod Package 2\n";
    static final long MAX_BYTES = 2L << 30;
    static final int MAX_MANIFEST = 1 << 20, MAX_XML = 8 << 20, MAX_MEMBERS = 20000;

    /** A choice the player has: on or off, or one of several. The values are "true"/"false" or the names of `choices`. */
    static final class Option {
        String key, label, description = "", row = "", column = "", preset;
        boolean toggle;
        final Map<String, String> choices = new LinkedHashMap<>(); // value -> label
        final Map<String, List<String>> patches = new HashMap<>(), uses = new HashMap<>();
    }
    /** One entry of an archive changed: replaced by a payload, or some of its bytes (runs) or of its texts (strings). Or, with
     *  a target, a whole file of the game: a new one, or one put in the place of the game's (whole: whatever that holds). */
    static final class Op {
        String archive, asset, original, patched, payload, target; int index; boolean whole;
        List<Run> runs; Map<String, Map<String, String>> strings;
    }
    static final class Run { int at; byte[] was, now; }
    private static final class Variant { String id; final Map<String, Set<String>> when = new HashMap<>(); final List<String> patches = new ArrayList<>(), uses = new ArrayList<>(); final List<Op> ops = new ArrayList<>(); }
    static final class FileRecord { String sha; long bytes; }
    /** What a set of choices comes to. */
    static final class Resolved { final List<Op> ops = new ArrayList<>(); final List<String> patches = new ArrayList<>(); }

    String id, name, version, author, description, sha;
    boolean plain; // a ZIP file of archives without a mod.json of its own
    final List<String> conflicts = new ArrayList<>();
    final Map<String, Option> options = new LinkedHashMap<>();
    final Map<String, FileRecord> files = new LinkedHashMap<>();
    private final List<Op> ops = new ArrayList<>();
    private final List<String> patches = new ArrayList<>();
    private final Map<String, List<Op>> sets = new HashMap<>();
    private final List<Variant> variants = new ArrayList<>();

    /** The reason in the interface's language, what exactly is wrong in the project's own words after it. */
    static IOException invalid(String detail) { return new IOException(L.t("حزمة المود تالفة أو غير صالحة: ", "The mod package is damaged or not valid: ") + L.ltr(detail)); }
    static IOException mismatch(String detail) { return new IOException(L.t("المود لا يطابق لعبتك: ", "The mod does not match your game: ") + L.ltr(detail)); }
    private static IOException unsupported(String what) { return new IOException(L.t("يحتاج هذا المود إلى ما لا يدعمه التطبيق بعد: ", "This mod needs what the app does not support yet: ") + L.ltr(what)); }

    // ---- reading mod.json ----

    static boolean isFormat2(byte[] manifest) {
        try { Object o = Json.read(utf8(manifest)); return o instanceof Map && ((Map<?, ?>) o).containsKey("schemaVersion"); } catch (IOException e) { return false; }
    }

    static ModPackage parse(byte[] manifest) throws IOException {
        if (manifest.length > MAX_MANIFEST) throw invalid("mod.json is too large");
        Object o;
        try { o = Json.read(utf8(manifest)); } catch (IOException e) { throw invalid(e.getMessage()); }
        ModPackage p = new ModPackage();
        try { p.read(map(o, "mod.json")); }
        catch (ClassCastException | NullPointerException e) { throw invalid("mod.json: a value of the wrong kind"); }
        p.sha = sha(manifest);
        return p;
    }

    private void read(Map<String, Object> m) throws IOException {
        if (!Long.valueOf(2).equals(m.get("schemaVersion")))
            throw new IOException(L.t("ليس مودًا بصيغة OCTR Mod Package 2، وهي الصيغة الوحيدة التي تُضاف من ملف.", "Not a mod in the OCTR Mod Package 2 format, the only one that can be added from a file."));
        plain = Boolean.TRUE.equals(m.get(PLAIN));
        Set<String> caps = new TreeSet<>(texts(m.get("requiresCapabilities"), "requiresCapabilities"));
        caps.removeAll(SUPPORTED);
        if (!caps.isEmpty()) throw unsupported(String.join(", ", caps));
        for (String k : m.keySet()) if (!FIELDS.contains(k)) throw invalid("unknown field " + k);
        for (String k : new String[] {"requires", "settings", "environment", "constraints", "variantSettings"}) if (m.containsKey(k) && !empty(m.get(k))) throw unsupported(k);

        id = text(m.get("id"), 80, "id");
        if (!id.matches("[a-z0-9][a-z0-9-]{0,79}")) throw invalid("id");
        version = text(m.get("version"), 40, "version");
        if (!version.matches("(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)")) throw invalid("version");
        name = text(m.get("name"), 200, "name").trim(); author = text(m.get("author"), 200, "author").trim();
        Object about = m.get("description");
        if (!(about instanceof String) || ((String) about).isEmpty() || ((String) about).length() > 4000) throw invalid("description");
        description = ((String) about).trim();
        if (m.containsKey("conflicts")) conflicts.addAll(texts(m.get("conflicts"), "conflicts"));
        Object online = map(m.get("compatibility"), "compatibility").get("online");
        if (!"allowed".equals(online) && !"offline-only".equals(online)) throw invalid("compatibility");

        Set<String> folded = new HashSet<>();
        long total = 0;
        for (Object r : list(m.get("files"), "files")) {
            Map<String, Object> f = map(r, "files");
            FileRecord x = new FileRecord();
            String path = path(f.get("file"));
            x.sha = hash(f.get("sha256"));
            if (!(f.get("bytes") instanceof Long) || (x.bytes = (Long) f.get("bytes")) < 0 || f.size() != 3) throw invalid("file record " + path);
            if (path.equals("mod.json") || !folded.add(path.toLowerCase(Locale.ROOT))) throw invalid("file listed twice: " + path);
            if (path.startsWith("archives/")) { // no operation names it: the file is the archive
                Op o = new Op();
                o.target = target(path); o.payload = path; o.patched = x.sha; o.whole = true;
                ops.add(o);
            } else if (path.toLowerCase(Locale.ROOT).startsWith("archives/")) throw invalid("path " + path);
            if ((total += x.bytes) > MAX_BYTES || folded.size() > MAX_MEMBERS) throw invalid("too large");
            files.put(path, x);
        }
        FileRecord mark = files.get(MARKER);
        if (mark == null || !mark.sha.equals(sha(MARK.getBytes(StandardCharsets.UTF_8)))) throw invalid(MARKER);

        if (m.containsKey("configuration")) options(map(m.get("configuration"), "configuration"));
        if (m.containsKey("operations")) operations(m.get("operations"), ops);
        if (m.containsKey("patches")) for (String x : texts(m.get("patches"), "patches")) patches.add(xml(x));
        if (m.containsKey("operationSets")) for (Map.Entry<String, Object> e : map(m.get("operationSets"), "operationSets").entrySet()) {
            List<Op> l = new ArrayList<>();
            operations(e.getValue(), l);
            sets.put(e.getKey(), l);
        }
        for (Option o : options.values()) {
            for (List<String> l : o.patches.values()) for (String x : l) xml(x);
            for (List<String> l : o.uses.values()) for (String x : l) if (!sets.containsKey(x)) throw invalid("unknown operation set " + x);
        }
        if (m.containsKey("variants")) {
            Set<String> ids = new HashSet<>();
            for (Object v : list(m.get("variants"), "variants")) { Variant x = variant(map(v, "variants")); if (!ids.add(x.id)) throw invalid("variant " + x.id + " twice"); variants.add(x); }
            if (variants.isEmpty() || variants.size() > 256) throw invalid("variants");
        } else if (!sets.isEmpty()) throw invalid("operationSets without variants");
    }

    private void options(Map<String, Object> m) throws IOException {
        if (m.isEmpty() || m.size() > 16) throw invalid("options");
        long combinations = 1;
        for (Map.Entry<String, Object> e : m.entrySet()) {
            Map<String, Object> r = map(e.getValue(), "option");
            Option o = new Option();
            o.key = e.getKey();
            String at = "option " + o.key;
            if (!token(o.key)) throw invalid(at);
            for (String k : r.keySet()) if (!Set.of("type", "label", "description", "default", "choices", "advanced", "row", "column", "patches", "useOperations").contains(k)) throw invalid(at + ": " + k);
            o.label = text(r.get("label"), 160, at);
            if (r.containsKey("description")) o.description = text(r.get("description"), 1000, at);
            o.toggle = "boolean".equals(r.get("type"));
            if (o.toggle) {
                if (!(r.get("default") instanceof Boolean) || r.containsKey("choices")) throw invalid(at);
                o.preset = r.get("default").toString();
                o.choices.put("false", ""); o.choices.put("true", "");
            } else {
                if (!"choice".equals(r.get("type"))) throw invalid(at);
                for (Map.Entry<String, Object> c : map(r.get("choices"), at).entrySet()) { if (!token(c.getKey())) throw invalid(at); o.choices.put(c.getKey(), text(c.getValue(), 160, at)); }
                if (o.choices.size() < 2 || o.choices.size() > 32 || !(r.get("default") instanceof String) || !o.choices.containsKey(o.preset = (String) r.get("default"))) throw invalid(at);
            }
            if (r.containsKey("row") || r.containsKey("column")) {
                if (!o.toggle) throw invalid(at);
                o.row = text(r.get("row"), 80, at); o.column = text(r.get("column"), 80, at);
            }
            byValue(r.get("patches"), o, o.patches, at);
            byValue(r.get("useOperations"), o, o.uses, at);
            if ((combinations *= o.choices.size()) > 2048) throw invalid("too many combinations of options");
            options.put(o.key, o);
        }
    }
    private static void byValue(Object v, Option o, Map<String, List<String>> to, String at) throws IOException {
        if (v == null) return;
        Map<String, Object> m = map(v, at);
        if (!m.keySet().equals(o.choices.keySet())) throw invalid(at);
        for (Map.Entry<String, Object> e : m.entrySet()) { List<String> l = texts(e.getValue(), at); if (l.size() > 16) throw invalid(at); to.put(e.getKey(), l); }
    }

    /** Where a whole file goes. Never the executable, its modules or the system's files: those are only changed by patches. */
    private static String target(Object o) throws IOException {
        String t = path(o), l = t.toLowerCase(Locale.ROOT);
        if (l.equals("eboot.bin") || l.startsWith("sce_sys/") || l.startsWith("sce_module/") || t.getBytes(StandardCharsets.UTF_8).length >= 1024) throw invalid("target " + t);
        if (l.startsWith("archives/") && !t.matches("archives/[A-Za-z0-9_-]+\\.[pP][aA][kK]")) throw invalid("target " + t);
        if (l.equals("archives/update.pak") || l.equals("archives/update2.pak")) throw unsupported(t); // the game's own newest files
        return t;
    }

    private void operations(Object v, List<Op> to) throws IOException {
        for (Object x : list(v, "operations")) {
            Map<String, Object> m = map(x, "operations");
            Object kind = m.get("kind");
            Op o = new Op();
            if (!m.containsKey("original_sha256")) throw invalid("operation fields");
            if (m.get("original_sha256") != null) o.original = hash(m.get("original_sha256"));
            if ("game_file".equals(kind)) {
                if (!m.keySet().equals(Set.of("kind", "target", "original_sha256", "patched_sha256", "payload"))) throw invalid("operation fields");
                o.target = target(m.get("target"));
            } else {
                boolean strings = "localized_strings".equals(kind), runs = m.containsKey("runs");
                if (!strings && !"archive_asset".equals(kind)) throw unsupported(String.valueOf(kind));
                if (!m.keySet().equals(strings ? Set.of("kind", "archive", "asset", "index", "original_sha256", "strings")
                    : Set.of("kind", "archive", "asset", "index", "original_sha256", "patched_sha256", runs ? "runs" : "payload")) || o.original == null) throw invalid("operation fields");
                o.archive = path(m.get("archive")); o.asset = path(m.get("asset"));
                if (!o.archive.matches("[A-Za-z0-9_-]+\\.[pP][aA][kK]")) throw invalid("archive " + o.archive);
                Object i = m.get("index");
                if (!(i instanceof Long) || (Long) i < 0 || (Long) i > Integer.MAX_VALUE) throw invalid("archive index");
                o.index = (int) (long) (Long) i;
                if (strings) { o.strings = strings(m.get("strings")); to.add(o); continue; }
                if (runs) { o.patched = hash(m.get("patched_sha256")); o.runs = runs(m.get("runs")); to.add(o); continue; }
            }
            o.patched = hash(m.get("patched_sha256"));
            FileRecord f = files.get(o.payload = path(m.get("payload")));
            if (f == null || !f.sha.equals(o.patched)) throw invalid("content of " + o.payload);
            to.add(o);
        }
    }
    private static List<Run> runs(Object v) throws IOException {
        List<Run> out = new ArrayList<>();
        java.util.TreeMap<Integer, Integer> taken = new java.util.TreeMap<>();
        for (Object x : list(v, "runs")) {
            List<Object> l = list(x, "runs");
            Run r = new Run();
            if (l.size() != 3 || !(l.get(0) instanceof Long) || (Long) l.get(0) < 0 || (Long) l.get(0) > Integer.MAX_VALUE) throw invalid("runs");
            r.at = (int) (long) (Long) l.get(0);
            for (int i = 1; i < 3; ++i) if (!(l.get(i) instanceof String) || !((String) l.get(i)).matches("(?:[0-9a-fA-F]{2})+")) throw invalid("runs");
            r.was = GamePatches.hex((String) l.get(1)); r.now = GamePatches.hex((String) l.get(2));
            Map.Entry<Integer, Integer> before = taken.lowerEntry(r.at == Integer.MAX_VALUE ? r.at : r.at + r.was.length);
            if (r.was.length != r.now.length || r.at > Integer.MAX_VALUE - r.was.length || before != null && before.getValue() > r.at) throw invalid("runs");
            taken.put(r.at, r.at + r.was.length);
            out.add(r);
        }
        if (out.isEmpty()) throw invalid("runs");
        return out;
    }
    private static Map<String, Map<String, String>> strings(Object v) throws IOException {
        Map<String, Map<String, String>> out = new java.util.TreeMap<>();
        for (Map.Entry<String, Object> e : map(v, "strings").entrySet()) {
            Map<String, String> fields = new java.util.TreeMap<>();
            for (Map.Entry<String, Object> f : map(e.getValue(), "strings").entrySet()) {
                if (f.getKey().isEmpty() || !(f.getValue() instanceof String) || ((String) f.getValue()).indexOf('\0') >= 0 || ((String) f.getValue()).length() > 4000) throw invalid("strings " + e.getKey());
                fields.put(f.getKey(), (String) f.getValue());
            }
            if (e.getKey().isEmpty() || fields.isEmpty()) throw invalid("strings");
            out.put(e.getKey(), fields);
        }
        if (out.isEmpty()) throw invalid("strings");
        return out;
    }

    private Variant variant(Map<String, Object> m) throws IOException {
        Variant v = new Variant();
        v.id = text(m.get("id"), 80, "variant");
        if (m.containsKey("when") && !empty(m.get("when"))) throw unsupported("when");
        for (String k : m.keySet()) if (!Set.of("id", "when", "whenOptions", "useOperations", "operations", "patches").contains(k)) throw unsupported(k);
        for (Map.Entry<String, Object> e : map(m.get("whenOptions"), "whenOptions").entrySet()) {
            Option o = options.get(e.getKey());
            Set<String> values = new HashSet<>();
            for (Object x : list(e.getValue(), "whenOptions")) {
                if (o == null || o.toggle != x instanceof Boolean || !o.choices.containsKey(String.valueOf(x))) throw invalid("condition of " + v.id);
                values.add(String.valueOf(x));
            }
            v.when.put(e.getKey(), values);
        }
        if (v.when.isEmpty()) throw invalid("condition of " + v.id);
        if (m.containsKey("patches")) for (String x : texts(m.get("patches"), "patches")) v.patches.add(xml(x));
        if (m.containsKey("operations")) operations(m.get("operations"), v.ops);
        if (m.containsKey("useOperations")) for (String x : texts(m.get("useOperations"), "useOperations")) {
            if (!sets.containsKey(x) || v.uses.contains(x)) throw invalid("operation set " + x);
            v.uses.add(x);
        }
        return v;
    }

    @SuppressWarnings("unchecked") private static Map<String, Object> map(Object o, String what) throws IOException { if (!(o instanceof Map)) throw invalid(what); return (Map<String, Object>) o; }
    @SuppressWarnings("unchecked") private static List<Object> list(Object o, String what) throws IOException { if (!(o instanceof List)) throw invalid(what); return (List<Object>) o; }
    private static List<String> texts(Object o, String what) throws IOException {
        List<String> l = new ArrayList<>();
        for (Object x : list(o, what)) { if (!(x instanceof String)) throw invalid(what); l.add((String) x); }
        return l;
    }
    private static boolean empty(Object o) { return o instanceof Map ? ((Map<?, ?>) o).isEmpty() : o instanceof List && ((List<?>) o).isEmpty(); }
    private static boolean token(String s) { return s.matches("[a-z0-9][a-z0-9-]{0,79}"); }
    /** One line, for the screen. */
    private static String text(Object o, int limit, String what) throws IOException {
        if (!(o instanceof String) || ((String) o).trim().isEmpty() || ((String) o).length() > limit || ((String) o).chars().anyMatch(c -> c < 32)) throw invalid(what);
        return (String) o;
    }
    private static String hash(Object o) throws IOException { if (!(o instanceof String) || !((String) o).matches("[0-9a-f]{64}")) throw invalid("SHA-256"); return (String) o; }
    /** A name inside the package or an archive; it is only compared, never opened. */
    static String path(Object o) throws IOException {
        if (!(o instanceof String)) throw invalid("path");
        String s = (String) o;
        if (s.isEmpty() || s.length() > 1000 || s.indexOf('\\') >= 0 || s.indexOf(':') >= 0 || s.indexOf('\0') >= 0) throw invalid("unsafe path " + s);
        for (String part : s.split("/", -1)) if (part.isEmpty() || part.equals(".") || part.equals("..")) throw invalid("unsafe path " + s);
        return s;
    }
    private String xml(String path) throws IOException { if (!path.endsWith(".xml") || !files.containsKey(path)) throw invalid("patch file " + path); return path; }

    // ---- the choices ----

    /** The saved choices (option=value) that still exist, the package's own for the rest. */
    Map<String, String> chosen(Map<String, String> saved) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Option o : options.values()) { String v = saved.get(o.key); out.put(o.key, v != null && o.choices.containsKey(v) ? v : o.preset); }
        return out;
    }
    private List<Variant> matching(Map<String, String> values) {
        List<Variant> out = new ArrayList<>();
        for (Variant v : variants) {
            boolean fits = true;
            for (Map.Entry<String, Set<String>> e : v.when.entrySet()) if (!e.getValue().contains(values.get(e.getKey()))) { fits = false; break; }
            if (fits) out.add(v);
        }
        return out;
    }
    Resolved resolve(Map<String, String> values) throws IOException {
        Resolved r = new Resolved();
        r.ops.addAll(ops);
        r.patches.addAll(patches);
        Set<String> used = new LinkedHashSet<>();
        if (!variants.isEmpty()) {
            List<Variant> fit = matching(values);
            if (fit.size() != 1) throw invalid(fit.size() + " variants for these options");
            used.addAll(fit.get(0).uses);
            r.patches.addAll(fit.get(0).patches);
            for (String s : used) r.ops.addAll(sets.get(s));
            r.ops.addAll(fit.get(0).ops);
        }
        for (Option o : options.values()) {
            r.patches.addAll(o.patches.getOrDefault(values.get(o.key), Collections.emptyList()));
            for (String s : o.uses.getOrDefault(values.get(o.key), Collections.emptyList())) if (used.add(s)) r.ops.addAll(sets.get(s));
        }
        return r;
    }
    /** Every combination of the options must come to exactly one variant. */
    private void checkCombinations() throws IOException {
        if (variants.isEmpty()) return;
        List<Option> all = new ArrayList<>(options.values());
        int total = 1;
        for (Option o : all) total *= o.choices.size();
        for (int n = 0; n < total; ++n) {
            Map<String, String> v = new HashMap<>();
            int k = n;
            for (Option o : all) { v.put(o.key, new ArrayList<>(o.choices.keySet()).get(k % o.choices.size())); k /= o.choices.size(); }
            if (matching(v).size() != 1) throw invalid("options that match no single variant");
        }
    }

    // ---- the patches ----

    /** One change to the executable: where, what, and what must be there (a code signature, the SHA-256 of the bytes replaced, or both). */
    static final class Change { String title, address, signature, expected; long at; int shift; byte[] value; }

    static List<Change> changes(byte[] xml) throws IOException {
        if (xml.length > MAX_XML) throw invalid("patch file too large");
        String s = utf8(xml), upper = s.toUpperCase(Locale.ROOT);
        if (upper.contains("<!DOCTYPE") || upper.contains("<!ENTITY")) throw invalid("patch file with declarations");
        List<Change> out = new ArrayList<>();
        List<String> titles = new ArrayList<>(), path = new ArrayList<>();
        StringBuilder in = new StringBuilder();
        String[] wrong = {null};
        try {
            javax.xml.parsers.SAXParserFactory.newInstance().newSAXParser().parse(new InputSource(new StringReader(s)), new DefaultHandler() {
                int lines = -1;
                @Override public InputSource resolveEntity(String a, String b) { return new InputSource(new StringReader("")); }
                private String name(String local, String q) { return q == null || q.isEmpty() ? local : q; }
                @Override public void startElement(String uri, String local, String q, Attributes a) {
                    String n = name(local, q);
                    path.add(n);
                    in.setLength(0);
                    if (n.equals("Metadata")) {
                        if (!"01.21".equals(a.getValue("AppVer")) || !"eboot.bin".equals(a.getValue("AppElf"))) wrong[0] = "patch for another version";
                        lines = 0;
                    } else if (n.equals("Line")) {
                        if (lines < 0) { wrong[0] = "patch line without its game"; return; }
                        ++lines;
                        try { out.add(change(a)); } catch (RuntimeException e) { wrong[0] = "patch line at " + a.getValue("Address"); }
                    }
                }
                @Override public void characters(char[] c, int from, int n) { in.append(c, from, n); }
                @Override public void endElement(String uri, String local, String q) {
                    String n = name(local, q);
                    if (n.equals("ID") && path.size() == 3 && path.get(1).equals("TitleID")) titles.add(in.toString());
                    if (n.equals("Metadata")) { if (lines == 0) wrong[0] = "patch without lines"; lines = -1; }
                    path.remove(path.size() - 1);
                }
            });
        } catch (org.xml.sax.SAXException | javax.xml.parsers.ParserConfigurationException e) { throw invalid("patch file is not valid XML"); }
        if (wrong[0] != null) throw invalid(wrong[0]);
        if (out.isEmpty() || titles.size() != 1 || !GameFolder.known(titles.get(0))) throw invalid("patch file for no known edition");
        for (Change c : out) c.title = titles.get(0);
        return out;
    }
    private static Change change(Attributes a) {
        Change c = new Change();
        c.address = a.getValue("Address");
        c.at = Long.decode(c.address);
        c.signature = a.getValue("Signature");
        c.expected = a.getValue("ExpectedSHA256");
        if (c.signature != null && c.signature.trim().isEmpty()) c.signature = null;
        if (c.signature != null && !c.signature.trim().matches("(?:[0-9a-fA-F]{2}|\\?\\?)(?:\\s+(?:[0-9a-fA-F]{2}|\\?\\?))*")) throw new IllegalArgumentException();
        if (c.expected != null && !c.expected.matches("[0-9a-f]{64}") || c.signature == null && c.expected == null) throw new IllegalArgumentException(); // every write says what it replaces
        String shift = a.getValue("SignatureOffset");
        c.shift = shift == null ? 0 : Integer.decode(shift);
        c.value = value(a.getValue("Type"), a.getValue("Value"));
        if (c.value.length == 0 || c.value.length > MAX_XML || c.shift < 0) throw new IllegalArgumentException();
        return c;
    }
    private static byte[] value(String type, String v) {
        ByteBuffer b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        switch (type) {
            case "bytes":
                v = v.replace(" ", "");
                if (v.length() % 2 != 0 || !v.matches("[0-9a-fA-F]*")) throw new IllegalArgumentException();
                return GamePatches.hex(v);
            case "bytes16": { int n = Integer.decode(v); if (n >>> 16 != 0) throw new IllegalArgumentException(); return Arrays.copyOf(b.putShort((short) n).array(), 2); }
            case "bytes32": { long n = Long.decode(v); if (n >>> 32 != 0) throw new IllegalArgumentException(); return Arrays.copyOf(b.putInt((int) n).array(), 4); }
            case "bytes64": { java.math.BigInteger n = v.matches("0[xX][0-9a-fA-F]+") ? new java.math.BigInteger(v.substring(2), 16) : new java.math.BigInteger(v); if (n.signum() < 0 || n.bitLength() > 64) throw new IllegalArgumentException(); return b.putLong(n.longValue()).array(); }
            case "float32": return Arrays.copyOf(b.putFloat((float) Double.parseDouble(v)).array(), 4);
            case "float64": return b.putDouble(Double.parseDouble(v)).array();
            case "utf8": return (v + "\0").getBytes(StandardCharsets.UTF_8);
            case "utf16": return (v + "\0").getBytes(StandardCharsets.UTF_16LE);
            default: throw new IllegalArgumentException();
        }
    }

    /** The edition this package's patches are for, "" when it has none. */
    String title(File dir) throws IOException { Set<String> x = xmls(); return x.isEmpty() ? "" : changes(content(dir, x.iterator().next())).get(0).title; }
    private Set<String> xmls() {
        Set<String> x = new LinkedHashSet<>(patches);
        for (Variant v : variants) x.addAll(v.patches);
        for (Option o : options.values()) for (List<String> l : o.patches.values()) x.addAll(l);
        return x;
    }

    // ---- adding ----

    /** A package unpacked and checked, waiting for the player's yes. */
    static final class Added { ModPackage pack; File dir; final Set<String> titles = new TreeSet<>(); }

    /** Unpacks a ZIP file into dir (new) and checks all of it: the list of files is complete and right, every combination
     *  of the options comes to one variant, every patch can be read. Nothing is left behind when it is refused. */
    static Added unpack(File zip, File dir) throws IOException { return unpack(zip, dir, zip.getName()); }
    /** called: the name the file had (.zip or .rar), for a mod without a mod.json. */
    static Added unpack(File zip, File dir, String called) throws IOException {
        Added a = new Added();
        a.dir = dir;
        boolean done = false;
        Saves.deleteTree(dir);
        try (ZipFile z = new ZipFile(zip)) {
            if (z.size() > MAX_MEMBERS) throw invalid("too many files");
            String manifest = null;
            Set<String> seen = new HashSet<>();
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                String n = name(e.nextElement()), plain = path(n.endsWith("/") ? n.substring(0, n.length() - 1) : n);
                if (!seen.add(plain.toLowerCase(Locale.ROOT))) throw invalid("name twice: " + plain);
                if (!n.endsWith("/") && plain.substring(plain.lastIndexOf('/') + 1).equals("mod.json")) { if (manifest != null) throw invalid("more than one mod.json"); manifest = plain; }
            }
            Map<String, ZipEntry> by = new HashMap<>();
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) { ZipEntry x = e.nextElement(); by.put(name(x), x); }
            Map<String, String> loose = manifest == null ? plain(z) : null; // file in the ZIP -> its place in the package
            byte[] m = loose != null ? plainManifest(z, by, loose, called) : bytes(z, by.get(manifest), MAX_MANIFEST);
            ModPackage p = a.pack = parse(m);
            p.checkCombinations();
            String prefix = loose != null ? "" : manifest.substring(0, manifest.length() - "mod.json".length());
            long room = 0;
            for (FileRecord f : p.files.values()) room += f.bytes;
            File data = new File(dir, "data");
            if (!data.mkdirs()) throw new IOException("mkdir " + data);
            if (dir.getUsableSpace() < room + (128L << 20)) throw new IOException(L.t("المساحة غير كافية", "Not enough storage"));
            int listed = 0;
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                String n = name(x);
                if (n.endsWith("/")) continue;
                if (!n.startsWith(prefix)) throw invalid("file outside the package: " + n);
                n = n.substring(prefix.length());
                if (loose != null && (n = loose.get(n)) == null) continue;
                if (n.equals("mod.json")) continue;
                FileRecord f = p.files.get(n);
                if (f == null) throw invalid("file not in the list: " + n);
                ++listed;
                File to = new File(data, f.sha), part = new File(data, "part");
                MessageDigest d = BootMaker.sha256();
                long got = 0;
                byte[] buf = new byte[1 << 16];
                try (InputStream in = z.getInputStream(x); FileOutputStream out = new FileOutputStream(part)) {
                    for (int k; (k = in.read(buf)) > 0; ) { if ((got += k) > f.bytes) break; out.write(buf, 0, k); d.update(buf, 0, k); }
                }
                if (got != f.bytes || !BootMaker.hex(d.digest()).equals(f.sha)) throw invalid("wrong content: " + n);
                Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            if (loose != null) { Files.write(new File(data, p.files.get(MARKER).sha).toPath(), MARK.getBytes(StandardCharsets.UTF_8)); ++listed; }
            if (listed != p.files.size()) throw invalid("files missing from the package");
            for (Op o : p.every()) if (o.target != null && o.target.startsWith("archives/")) try (FileInputStream in = new FileInputStream(p.file(dir, o.payload))) { new ModArchive(in.getChannel()); } catch (IOException e) { throw invalid(o.target + ": " + e.getMessage()); }
            for (String x : p.xmls()) a.titles.add(changes(p.content(dir, x)).get(0).title);
            if (a.titles.size() > 1) throw unsupported("patches for more than one edition");
            Files.write(new File(dir, "mod.json").toPath(), m);
            done = true;
            return a;
        } catch (java.util.zip.ZipException | IllegalArgumentException e) { throw invalid("ZIP: " + e.getMessage()); }
        finally { if (!done) Saves.deleteTree(dir); }
    }
    /** Some ZIP files made on Windows have its separator in their names; readers there take it for this one. */
    private static String name(ZipEntry e) { return e.getName().replace('\\', '/'); }
    private List<Op> every() {
        List<Op> l = new ArrayList<>(ops);
        for (List<Op> x : sets.values()) l.addAll(x);
        for (Variant v : variants) l.addAll(v.ops);
        return l;
    }

    // A ZIP file without a mod.json, as many racers and tracks come: game archives, perhaps with notes and pictures. Its
    // archives become the whole archives of a package made here; anything that would need more than that is refused.
    private static final Set<String> BESIDE = Set.of("txt", "md", "png", "jpg", "jpeg");
    private static Map<String, String> plain(ZipFile z) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        Set<String> taken = new HashSet<>(), folders = new HashSet<>();
        for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
            ZipEntry x = e.nextElement();
            if (name(x).endsWith("/")) continue;
            String n = name(x), file = n.substring(n.lastIndexOf('/') + 1), l = file.toLowerCase(Locale.ROOT);
            if (BESIDE.contains(l.substring(l.lastIndexOf('.') + 1)) || l.equals("modsync.json") || l.equals("build-report.json")) continue;
            if (!l.endsWith(".pak")) throw new IOException(L.t("لا يحوي الملف mod.json ولا أرشيفات لعبة وحدها، فلا يُعرف كيف يُضاف: ", "The file has no mod.json and is not only game archives, so how to add it is not known: ") + L.ltr(file));
            if (!taken.add(l)) throw invalid("archive twice: " + file);
            folders.add(n.substring(0, n.length() - file.length()));
            out.put(n, "archives/" + file);
        }
        if (out.isEmpty()) throw invalid("no mod.json");
        if (folders.size() > 1) throw new IOException(L.t("يحوي الملف أكثر من مود في مجلدات منفصلة؛ أضف كلًا منها في ملف ZIP وحده.", "The file holds more than one mod in separate folders; add each in a ZIP file of its own."));
        return out;
    }
    private static byte[] plainManifest(ZipFile z, Map<String, ZipEntry> by, Map<String, String> loose, String called) throws IOException {
        List<String> names = new ArrayList<>(loose.values());
        Collections.sort(names);
        String name = called.replaceAll("(?i)\\.(zip|rar)$", "").replaceAll("[\\x00-\\x1f\"\\\\]", " ").trim();
        if (name.isEmpty()) name = "Mod";
        if (name.length() > 120) name = name.substring(0, 120);
        String id = "pak-" + sha(String.join("\n", names).toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)).substring(0, 12);
        StringBuilder s = new StringBuilder("{\"schemaVersion\":2,\"" + PLAIN + "\":true,\"id\":\"" + id + "\",\"name\":\"" + name
            + "\",\"version\":\"1.0.0\",\"author\":\"-\",\"description\":\"-\",\"requiresCapabilities\":[],\"compatibility\":{\"online\":\"offline-only\"},\"files\":[");
        s.append("{\"file\":\"" + MARKER + "\",\"sha256\":\"" + sha(MARK.getBytes(StandardCharsets.UTF_8)) + "\",\"bytes\":" + MARK.length() + "}");
        byte[] buf = new byte[1 << 16];
        long all = 0;
        for (Map.Entry<String, String> f : loose.entrySet()) {
            target(f.getValue()); // a name the game can have, before it is written into the text
            MessageDigest d = BootMaker.sha256();
            long n = 0;
            try (InputStream in = z.getInputStream(by.get(f.getKey()))) { for (int k; (k = in.read(buf)) > 0; n += k) { d.update(buf, 0, k); if ((all += k) > MAX_BYTES) throw invalid("too large"); } }
            s.append(",{\"file\":\"" + f.getValue() + "\",\"sha256\":\"" + BootMaker.hex(d.digest()) + "\",\"bytes\":" + n + "}");
        }
        return s.append("]}").toString().getBytes(StandardCharsets.UTF_8);
    }
    private static byte[] bytes(ZipFile z, ZipEntry e, int limit) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        try (InputStream in = z.getInputStream(e)) { for (int n; (n = in.read(buf)) > 0; ) { out.write(buf, 0, n); if (out.size() > limit) throw invalid("mod.json is too large"); } }
        return out.toByteArray();
    }

    /** Where a file of an added package is. */
    File file(File dir, String path) { return new File(new File(dir, "data"), files.get(path).sha); }
    /** Whether it brings archives that only OCTR's PC version can open (ModArchive.locked). */
    boolean locked(File dir) throws IOException {
        for (String p : files.keySet()) if (p.toLowerCase(java.util.Locale.ROOT).endsWith(".pak") && file(dir, p).isFile() && ModArchive.locked(file(dir, p))) return true;
        return false;
    }
    /** A small file of it, checked again: the folder can be changed by other apps. */
    byte[] content(File dir, String path) throws IOException {
        File f = file(dir, path);
        if (f.length() > MAX_XML) throw invalid("patch file too large");
        byte[] b = Files.readAllBytes(f.toPath());
        if (!sha(b).equals(files.get(path).sha)) throw invalid("wrong content: " + path);
        return b;
    }

    static String sha(byte[] b) { return BootMaker.hex(BootMaker.sha256().digest(b)); }
    private static String utf8(byte[] b) throws IOException {
        try {
            String s = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
            return s.startsWith("\ufeff") ? s.substring(1) : s;
        } catch (CharacterCodingException e) { throw invalid("text that is not UTF-8"); }
    }

    // ---- the saved choices: settings/mod-options.properties, ID/OPTION=value ----

    static Map<String, String> saved(Properties p, String id) {
        Map<String, String> m = new HashMap<>();
        for (String k : p.stringPropertyNames()) if (k.startsWith(id + "/")) m.put(k.substring(id.length() + 1), p.getProperty(k));
        return m;
    }
    static void save(Properties p, String id, String option, String value) { p.setProperty(id + "/" + option, value); }
    static void forget(Properties p, String id) { for (String k : p.stringPropertyNames()) if (k.startsWith(id + "/")) p.remove(k); }
}
