package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;
import java.util.Properties;

/** The touch controls editor's unsaved work (EditorDraft): save, discard, a draft that comes back after the app is
 *  closed, reset, other layouts, and layouts stored by earlier versions. Run: tests/launcher/run.sh */
public class EditorDraftTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final int CROSS = 0, L2 = 4, DOWN = 9;

    public static void main(String[] args) throws Exception {
        File dir = new File(Files.createTempDirectory("draft").toFile(), "settings/controls");
        dir.mkdirs();
        File draft = new File(dir, EditorDraft.FILE);

        EditorDraft d = new EditorDraft(dir);
        check(d.id.equals("default") && !d.dirty() && !d.restored, "a new install: the default layout, nothing to save");
        d.keep();
        check(dir.list().length == 0, "looking stores nothing");

        // ---- the whole setup, left without saving, and found again ----
        d.layout.toggle.enabled = true; d.layout.toggle.primary = CROSS; d.layout.toggle.secondary = DOWN; d.layout.toggle.mode = ButtonToggle.HOLD;
        d.layout.x[L2] = .2f;
        check(d.dirty() && d.edited(), "changes are seen");
        d.keep();
        check(draft.isFile() && !new File(dir, "default.properties").exists() && !Controls.load(dir, "default").toggle.enabled, "the draft is kept apart: the game still gets the stored layout");
        d = new EditorDraft(dir);
        check(d.restored && d.dirty() && d.layout.toggle.active() && ButtonToggle.HOLD.equals(d.layout.toggle.mode) && d.layout.x[L2] == .2f, "opened again: the unsaved work is back");

        // ---- save ----
        d.save();
        check(!d.dirty() && !draft.exists(), "saved: nothing left to save, no draft");
        d = new EditorDraft(dir);
        ButtonToggle t = d.layout.toggle;
        check(!d.restored && !d.dirty() && t.active() && t.primary == CROSS && t.secondary == DOWN && ButtonToggle.HOLD.equals(t.mode) && d.layout.x[L2] == .2f, "after a restart: every setting as saved");
        check(Controls.load(dir, Controls.active(dir)).toggle.active(), "the game gets it");

        // ---- discard ----
        t.mode = ButtonToggle.TAP; d.layout.size[CROSS] = 1.5f; d.keep();
        d.discard();
        check(!d.dirty() && !draft.exists() && ButtonToggle.HOLD.equals(d.layout.toggle.mode) && d.layout.size[CROSS] == 1, "discard: the saved layout, no draft");
        check(!new EditorDraft(dir).restored, "and nothing comes back later");

        // ---- reset is a change like any other until it is saved ----
        d.reset();
        check(d.dirty() && Controls.load(dir, "default").toggle.enabled, "reset: on the screen only");
        d.keep();
        check(new EditorDraft(dir).restored, "an unsaved reset is a draft too");
        d.save();
        check(!new File(dir, "default.properties").exists() && !d.dirty(), "a saved reset leaves the original layout, not marked as changed");

        // ---- another layout ----
        d.select("custom1");
        check(d.dirty() && !d.edited(), "another layout chosen: to be saved, nothing edited");
        d.layout.hidden[L2] = true; d.keep();
        d = new EditorDraft(dir);
        check(d.id.equals("custom1") && d.restored && d.layout.hidden[L2] && Controls.active(dir).equals("default"), "the draft remembers its layout; the one in use is still the saved one");
        d.save();
        check(Controls.active(dir).equals("custom1") && Controls.load(dir, "custom1").hidden[L2] && !Controls.load(dir, "default").hidden[L2], "saved: used from now on, the other layouts untouched");

        // ---- small differences, restore, broken drafts ----
        d.layout.x[CROSS] += .0002f;
        check(!d.dirty(), "a shift too small to see is not a change");
        d.layout.x[CROSS] += .01f; d.keep();
        Controls.reset(dir, "compact");
        check(draft.isFile(), "restoring another layout leaves the draft");
        Controls.reset(dir, "custom1");
        check(!draft.exists() && !new EditorDraft(dir).restored, "restoring this layout removes its draft: the old work does not come back");
        Files.write(draft.toPath(), "layout=nothing\ncross=x\n".getBytes());
        check(!new EditorDraft(dir).restored, "a draft for an unknown layout is ignored");
        Files.write(draft.toPath(), "layout=custom2\ncross=x,y\ntoggle.on=1\ntoggle.primary=down\n".getBytes());
        d = new EditorDraft(dir);
        check(d.id.equals("custom2") && !d.layout.toggle.enabled && d.layout.x[CROSS] == Controls.CONTROLS[CROSS].x, "broken values in a draft fall back to the original ones");

        // ---- a layout stored by an earlier version opens unchanged and is not "changed" by looking ----
        Properties old = new Controls.Layout().toProperties();
        old.setProperty("l2", "0.15,0.88,1.3,0.7,0");
        for (String k : new String[] {"toggle", "toggle.on", "toggle.primary", "toggle.secondary", "toggle.mode", "toggle.default"}) old.remove(k);
        draft.delete();
        Mods.store(new File(dir, "custom1.properties"), old);
        byte[] before = Files.readAllBytes(new File(dir, "custom1.properties").toPath());
        d = new EditorDraft(dir); d.keep();
        check(d.id.equals("custom1") && !d.dirty() && d.layout.size[L2] == 1.3f && !d.layout.toggle.enabled && java.util.Arrays.equals(before, Files.readAllBytes(new File(dir, "custom1.properties").toPath())), "an earlier version's layout: as it was");

        // ---- the picture of the screen keeps the screen's shape ----
        int[] s = ControlsEditor.Stage.fit(500, 300, 2480 / 1116f);
        check(s[0] == 500 && s[1] == 225, "fits by width");
        s = ControlsEditor.Stage.fit(900, 300, 2480 / 1116f);
        check(s[1] == 300 && s[0] == 667, "fits by height");
        for (int i = 0; i < Controls.CONTROLS.length; ++i) check(!Controls.title(i).trim().isEmpty(), "a name for " + Controls.NAMES[i]);

        File top = dir.getParentFile().getParentFile();
        try (java.util.stream.Stream<java.nio.file.Path> all = Files.walk(top.toPath())) { all.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        System.out.println("EditorDraftTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
