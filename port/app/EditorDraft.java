package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/** What the touch controls editor (ControlsEditor) works on: one layout, what is stored for it, and the unsaved work.
 *  Unsaved work is kept in a draft beside the layouts (settings/controls/draft.properties) until it is saved or thrown
 *  away by the player's own choice, so leaving by accident, a call, or Android closing the app loses nothing. The
 *  game never reads the draft: only save() changes a layout, or which one is used.
 *
 *  Plain Java (no Android): tests/launcher/EditorDraftTest.java. */
final class EditorDraft {
    static final String FILE = "draft.properties";
    private final File dir;
    private String active;               // the layout in use, as stored
    private Controls.Layout stored;      // the edited layout as it is stored
    String id;
    Controls.Layout layout;              // the edited layout as it is on the screen
    /** Whether open() found unsaved work from an earlier visit. */
    final boolean restored;

    EditorDraft(File layoutDir) {
        dir = layoutDir;
        active = Controls.active(dir);
        Properties p = read(new File(dir, FILE));
        String was = p.getProperty("layout", "");
        boolean known = java.util.Arrays.asList(Controls.EDITED).contains(was);
        select(known ? was : active);
        if (known) layout = Controls.Layout.from(p, Controls.builtin(was));
        restored = known && dirty();
    }

    /** Another layout, as stored. The present one's unsaved work is dropped: ask first (edited()). */
    void select(String other) {
        id = other;
        stored = Controls.load(dir, id);
        layout = stored.copy();
    }
    Controls.Layout stored() { return stored; }
    /** Whether the layout on the screen differs from the stored one. */
    boolean edited() { return !same(layout, stored); }
    /** The driving view's layout: used beside the chosen one, never in its place. */
    boolean driving() { return id.equals(Controls.DRIVING); }
    /** Whether leaving now would lose something: a changed layout, or another layout chosen. */
    boolean dirty() { return edited() || !driving() && !id.equals(active); }

    /** Keeps the unsaved work, or removes the draft when there is none. */
    void keep() {
        File f = new File(dir, FILE), next = new File(dir, FILE + ".new");
        if (!dirty()) { f.delete(); return; }
        Properties p = layout.toProperties();
        p.setProperty("layout", id);
        try (OutputStream out = new FileOutputStream(next)) { p.store(out, "unsaved work of the touch controls editor"); }
        catch (java.io.IOException e) { next.delete(); return; }
        if (!next.renameTo(f)) next.delete();
    }
    /** Stores the layout and makes it the one used (the driving view's is used anyway); one back in its original form is stored as "nothing changed". */
    void save() throws Exception {
        if (same(layout, Controls.builtin(id))) new File(dir, id + ".properties").delete();
        else Controls.save(dir, id, layout);
        if (!driving()) { Controls.setActive(dir, id); active = id; }
        stored = layout.copy();
        keep();
    }
    /** Throws the unsaved work away: the layout in use, as stored. */
    void discard() {
        select(active);
        keep();
    }
    /** The layout's original form, on the screen only: save() keeps it. */
    void reset() { layout = Controls.builtin(id); }

    /** The same places, sizes, opacities, hidden buttons and buttons for Sticky Hold (places to a thousandth of the screen's height: less is not seen). */
    static boolean same(Controls.Layout a, Controls.Layout b) {
        for (int i = 0; i < a.x.length; ++i)
            if (far(a.x[i], b.x[i]) || far(a.y[i], b.y[i]) || far(a.size[i], b.size[i]) || far(a.alpha[i], b.alpha[i]) || a.hidden[i] != b.hidden[i]) return false;
        return java.util.Arrays.equals(a.sticky, b.sticky);
    }
    private static boolean far(float a, float b) { return Math.abs(a - b) > .001f; }
    private static Properties read(File f) {
        Properties p = new Properties();
        if (f.isFile()) try (InputStream in = new FileInputStream(f)) { p.load(in); } catch (Exception e) { p.clear(); }
        return p;
    }
}
