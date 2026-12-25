package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** A picture of the player's own behind the main menu, in place of the app's. It is copied from where the player picked it to
 *  settings/menu-picture.jpg, stays on the phone, and is never part of the app or of a report. */
final class MenuPicture {
    private MenuPicture() { }
    static final String AT = "menu_picture_at"; // which part of a wide picture is shown: 0 its left edge .. 100 its right one
    private static final int MOST = 2400;       // px of its longer side

    static File file(Context c) { return new File(Mods.settingsDir(c), "menu-picture.jpg"); }

    static int at(String stored) { try { return Math.max(0, Math.min(100, Integer.parseInt(stored))); } catch (NumberFormatException e) { return 50; } }

    /** The user's custom picture if present, otherwise the bundled default shipped in the APK. */
    static android.graphics.Bitmap load(Context c) {
        File custom = file(c);
        if (custom.isFile()) {
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(custom.getPath());
            if (b != null) return b;
        }
        try {
            int id = c.getResources().getIdentifier("menu_default_bg", "drawable", c.getPackageName());
            if (id == 0) return null;
            try (InputStream in = c.getResources().openRawResource(id)) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inScaled = false; // keep the bundled art's pixels as authored
                return BitmapFactory.decodeStream(in, null, o);
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    static boolean hasCustom(Context c) { return file(c).isFile(); }

    static void set(Context c, android.net.Uri from) throws IOException {
        byte[] all;
        try (InputStream in = c.getContentResolver().openInputStream(from)) {
            if (in == null) throw new IOException("empty");
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); if (out.size() > 40 << 20) throw new IOException("> 40 MB"); }
            all = out.toByteArray();
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(all, 0, all.length, o);
        o.inSampleSize = sample(o.outWidth, o.outHeight);
        o.inJustDecodeBounds = false;
        Bitmap b = BitmapFactory.decodeByteArray(all, 0, all.length, o);
        if (b == null) throw new IOException(L.t("ليست صورة يمكن قراءتها", "not a picture that can be read"));
        File to = file(c), part = new File(to.getPath() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) { if (!b.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw new IOException("JPEG"); }
        if (!part.renameTo(to)) { part.delete(); throw new IOException(to.getName()); }
    }
    /** Every how many pixels one is read, so that a large photo does not fill the memory. */
    static int sample(int w, int h) { int s = 1; while (Math.max(w, h) / (s * 2) >= MOST) s *= 2; return s; }

    /** The part of a picture (left, top, right, bottom in its own pixels) that fills w x h without being stretched. at: 0..1 along what is cut off
     *  at the sides; zoom: 1 shows the most.
     *  seenL, seenR: the part of w that nothing covers; at is brought to its middle. */
    static float[] part(float pw, float ph, float w, float h, float seenL, float seenR, float at, float zoom) {
        float k = Math.max(w / pw, h / ph) * zoom, sw = w / k, sh = h / k;
        float l = Math.max(0, Math.min(pw - sw, pw * at - (seenL + seenR) / 2 / k)), t = (ph - sh) / 2;
        return new float[] {l, t, l + sw, t + sh};
    }
}
