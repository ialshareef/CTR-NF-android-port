package dev.ctrnf.testapp;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** The game's files for an online start: runs port/online/prepare_online.py, which runs OCTR's own scripts unchanged, in a
 *  process of its own, and takes what it says. Nothing in the app calls it yet: the app has no Python to run it with.
 *
 *  Plain Java (no Android); tests/ryunet/OnlinePrepRun.java runs it on a computer. */
final class OnlinePrep {
    private OnlinePrep() { }

    static final class Result {
        /** The values that the loader reads. */
        final Map<String, String> env = new LinkedHashMap<>();
        /** What was left out, for the log. */
        final List<String> notes = new ArrayList<>();
        /** The changes to the game's code that every online player has (BBPATCH2). */
        File code;
    }

    /** PYTHON: the command, up to the script. OCTR: the folder that bundle.py made. OUT: this edition's own folder, kept
     *  between starts (the scripts make again only what changed). ENV and ITEMS: RyuNet.prepare's, and BB_LANGUAGE. */
    static Result run(List<String> python, File script, File octr, File game, File out, String title, Map<String, String> env,
                      Map<String, Object> items, int seconds, Consumer<String> log) throws IOException, InterruptedException {
        if (!out.isDirectory() && !out.mkdirs()) throw new IOException("no folder for the online files");
        elf(new File(game, "eboot.bin"), new File(out, "eboot.elf"));
        Map<String, Object> ask = new LinkedHashMap<>();
        ask.put("octr", octr.getPath()); ask.put("game", game.getPath()); ask.put("out", out.getPath()); ask.put("title", title);
        ask.put("env", env); ask.put("items", items);
        File request = new File(out, "request.json"), answer = new File(out, "result.json");
        Files.deleteIfExists(answer.toPath()); // an old answer is never taken for this one's
        Files.write(request.toPath(), json(ask).getBytes(StandardCharsets.UTF_8));
        List<String> command = new ArrayList<>(python);
        command.add(script.getPath()); command.add(request.getPath());
        Process p = new ProcessBuilder(command).redirectErrorStream(true).directory(out).start();
        p.getOutputStream().close();
        String[] last = {""};
        Thread reader = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String l; (l = r.readLine()) != null; ) { last[0] = l; log.accept("A| online files: " + l); }
            } catch (IOException e) { /* the process was ended */ }
        }, "online-files");
        reader.start();
        try {
            if (!p.waitFor(seconds, TimeUnit.SECONDS)) throw new IOException("the online files took too long");
        } finally { p.destroyForcibly(); }
        reader.join(2000);
        if (p.exitValue() != 0 || !answer.isFile()) throw new IOException("the online files were not made: " + last[0]);
        return read(answer, new File(out, "patches.bin"));
    }

    static Result read(File answer, File code) throws IOException {
        Result r = new Result();
        try {
            Map<String, Object> said = MiniJson.object(MiniJson.parse(new String(Files.readAllBytes(answer.toPath()), StandardCharsets.UTF_8)));
            for (Map.Entry<String, Object> e : MiniJson.object(said.get("env")).entrySet()) {
                if (!e.getKey().matches("BB_[A-Z0-9_]+") || !(e.getValue() instanceof String)) throw new IOException("the online files' answer is damaged");
                r.env.put(e.getKey(), (String) e.getValue());
            }
            for (Object n : MiniJson.array(said.get("notes"))) r.notes.add(String.valueOf(n));
        } catch (IllegalArgumentException e) { throw new IOException("the online files' answer is damaged", e); }
        for (String needed : new String[] {"BB_ONLINE_MODE_HOOK", "BB_MOD_FILE_MAP", "BB_ARCHIVE_PATCHES", "BB_ONLINE_CONTENT"})
            if (r.env.getOrDefault(needed, "").isEmpty()) throw new IOException("the online files lack " + needed);
        if (!code.isFile()) throw new IOException("the online files lack the changes to the code");
        r.code = code;
        return r;
    }

    /** The executable without its wrapper; kept while the game's file is the same. */
    static void elf(File eboot, File to) throws IOException {
        File mark = new File(to.getPath() + ".of");
        String of = eboot.length() + " " + eboot.lastModified();
        if (to.isFile() && mark.isFile() && of.equals(new String(Files.readAllBytes(mark.toPath()), StandardCharsets.US_ASCII))) return;
        Files.deleteIfExists(mark.toPath());
        try (RandomAccessFile f = new RandomAccessFile(eboot, "r")) {
            new BootMaker.Elf("eboot.bin", f.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, f.length())).write(to);
        }
        Files.write(mark.toPath(), of.getBytes(StandardCharsets.US_ASCII));
    }

    static String json(Object v) {
        if (v == null || v instanceof Boolean) return String.valueOf(v);
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) throw new IllegalArgumentException("not a number");
            return d % 1 == 0 && Math.abs(d) < 1L << 53 ? String.valueOf((long) d) : String.valueOf(d);
        }
        StringBuilder s = new StringBuilder();
        if (v instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) s.append(s.length() == 0 ? "{" : ",").append(json(String.valueOf(e.getKey()))).append(':').append(json(e.getValue()));
            return s.length() == 0 ? "{}" : s.append('}').toString();
        }
        if (v instanceof List) {
            for (Object o : (List<?>) v) s.append(s.length() == 0 ? "[" : ",").append(json(o));
            return s.length() == 0 ? "[]" : s.append(']').toString();
        }
        s.append('"');
        for (char c : String.valueOf(v).toCharArray()) {
            if (c == '"' || c == '\\') s.append('\\').append(c);
            else if (c < 32) s.append(String.format("\\u%04x", (int) c));
            else s.append(c);
        }
        return s.append('"').toString();
    }
}
