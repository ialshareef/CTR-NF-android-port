package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.DisplayMetrics;
import android.view.View;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/** How the game's picture is placed on the phone's screen (not the render resolution: that is Graphics, Mods.java).
 *  The presenter (present/bbpresent-pacing.patch, view_rects) does it with the layer's geometry: no copy, no shader,
 *  no cost. The choice is kept in settings/display.properties and goes to the presenter's environment each time the
 *  game screen opens (MainActivity), so a change needs no reinstall and no new game start. */
final class Display {
    static final String[] MODES = {"fit", "stretch", "crop", "integer", "aspect"};
    static final String[] ASPECTS = {"4:3", "16:10", "16:9", "18:9", "20:9", "21:9"};

    static File state(Context c) { return new File(Mods.settingsDir(c), "display.properties"); }

    static String mode(Properties p) {
        String m = p.getProperty("mode", "fit");
        for (String k : MODES) if (k.equals(m)) return m;
        return "fit";
    }
    /** W:H from 1:1 to 100:100, as the presenter accepts it, else 16:9. */
    static int[] aspect(Properties p) {
        String[] a = p.getProperty("aspect", "16:9").split(":");
        try {
            int w = Integer.parseInt(a[0].trim()), h = Integer.parseInt(a[1].trim());
            if (w > 0 && h > 0 && w <= 100 && h <= 100) return new int[] {w, h};
        } catch (RuntimeException ignored) { }
        return new int[] {16, 9};
    }
    static int zoom(Properties p) {
        try { int z = Integer.parseInt(p.getProperty("zoom", "100")); return z >= 50 && z <= 100 ? z : 100; }
        catch (NumberFormatException e) { return 100; }
    }

    /** The screen mode (its place in the lists) whose refresh rate a 45 FPS game divides evenly: same size as now, the
     *  lowest multiple of 45. -1 for any other limit (they already fit 60 and 120 Hz) or when the screen has none. */
    static int evenMode(int fpsLimit, int width, int height, int[] w, int[] h, float[] hz) {
        int best = -1;
        if (fpsLimit == 45) for (int i = 0; i < hz.length; ++i) {
            float times = hz[i] / 45;
            if (w[i] == width && h[i] == height && Math.round(times) >= 1 && Math.abs(times - Math.round(times)) < .02f && (best < 0 || hz[i] < hz[best])) best = i;
        }
        return best;
    }

    /** The presenter's environment for the stored choice (nothing for the default). */
    static Map<String, String> env(Context c) {
        Properties p = Mods.load(state(c));
        Map<String, String> e = new LinkedHashMap<>();
        String m = mode(p);
        if (!m.equals("fit")) e.put("BB_PRESENT_SCALE", m);
        if (m.equals("aspect")) { int[] a = aspect(p); e.put("BB_PRESENT_ASPECT", a[0] + ":" + a[1]); }
        if (zoom(p) != 100) e.put("BB_PRESENT_ZOOM", String.valueOf(zoom(p)));
        return e;
    }

    /** The modes as the display page lists them, "name — what it does", in the order of MODES. */
    static String[] modeLabels() {
        return new String[] {
            L.t("احتواء مع حفظ النسبة (الافتراضي) — الصورة كاملة بنسبتها الأصلية 16:9، وأشرطة سوداء على الجانبين", "Fit / Maintain Aspect Ratio (default) — the whole picture in its own 16:9 shape, black bars at the sides"),
            L.t("تمديد — تملأ الشاشة كلها، وتتغير نسبة الصورة (تمدد أفقي)", "Stretch — fills the whole screen; the picture's shape changes (stretched sideways)"),
            L.t("قص لملء الشاشة — تملأ الشاشة بنسبتها الأصلية، ويُقص الزائد من الأعلى والأسفل", "Crop to Fill (Fill Screen) — fills the screen in its own shape; the extra at the top and bottom is cut off"),
            L.t("تكبير بعدد صحيح — مضاعف صحيح لبكسلات الصورة (على هذه الشاشة 1×)، دون أي تحجيم كسري", "Integer Scaling — a whole multiple of the picture's pixels (1× on this screen), no fractional scaling"),
            L.t("نسبة مخصصة — الصورة كاملة بالنسبة التي تختارها", "Custom Aspect Ratio — the whole picture in the shape you choose")};
    }
    /** The choice in the interface's language (describe: for the log and the diagnostics). */
    static String shown(Properties p) {
        int[] a = aspect(p);
        return L.head(modeLabels()[java.util.Arrays.asList(MODES).indexOf(mode(p))]) + (mode(p).equals("aspect") ? " " + a[0] + ":" + a[1] : "")
            + (zoom(p) != 100 ? L.t("، التكبير ", ", zoom ") + zoom(p) + "%" : "");
    }
    static String describe(Properties p) {
        String m = mode(p);
        int[] a = aspect(p);
        return m + (m.equals("aspect") ? " " + a[0] + ":" + a[1] : "") + (zoom(p) != 100 ? ", zoom " + zoom(p) + "%" : "");
    }

    /** The same geometry as view_rects in the presenter: src (in the buffer) and dst (in the window). */
    static void rects(String mode, int[] aspect, int zoom, int w, int h, int bw, int bh, Rect src, Rect dst) {
        src.set(0, 0, bw, bh);
        long dw = w, dh = h;
        switch (mode) {
            case "stretch": break;
            case "crop":
                if ((long) w * bh > (long) h * bw) { long sh = (long) bw * h / w; src.top = (int) ((bh - sh) / 2); src.bottom = src.top + (int) sh; }
                else { long sw = (long) bh * w / h; src.left = (int) ((bw - sw) / 2); src.right = src.left + (int) sw; }
                break;
            case "integer": {
                int k = Math.min(w / bw, h / bh);
                if (k >= 1) { dw = (long) bw * k; dh = (long) bh * k; break; }
                int d = 2;
                while (bw / d > w || bh / d > h) ++d;
                dw = bw / d; dh = bh / d;
                break;
            }
            default: {
                long an = mode.equals("aspect") ? aspect[0] : bw, ad = mode.equals("aspect") ? aspect[1] : bh;
                dh = (long) w * ad / an;
                if (dh > h) { dh = h; dw = (long) h * an / ad; }
            }
        }
        dw = dw * zoom / 100; dh = dh * zoom / 100;
        dst.set((int) ((w - dw) / 2), (int) ((h - dh) / 2), (int) ((w - dw) / 2 + dw), (int) ((h - dh) / 2 + dh));
    }

    /** The phone's screen in landscape (its real shape) with the game's 1920×1080 picture placed as the presenter
     *  will place it. The test picture has a circle and a 16:9 frame: a stretched circle shows the distortion, a cut
     *  frame shows the crop. */
    static final class Preview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int sw, sh;
        private String mode = "fit";
        private int[] aspect = {16, 9};
        private int zoom = 100;

        Preview(Context c) {
            super(c);
            DisplayMetrics m = c.getResources().getDisplayMetrics();
            sw = Math.max(m.widthPixels, m.heightPixels);
            sh = Math.min(m.widthPixels, m.heightPixels);
        }
        void show(Properties p) { mode = mode(p); aspect = aspect(p); zoom = zoom(p); invalidate(); }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            // At most half the window's height (in landscape the full width would fill the whole screen).
            int w = Math.min(MeasureSpec.getSize(wSpec), (int) ((long) getResources().getDisplayMetrics().heightPixels / 2 * sw / sh));
            setMeasuredDimension(w, (int) ((long) w * sh / sw));
        }

        @Override protected void onDraw(Canvas canvas) {
            final int w = getWidth(), h = getHeight(), bw = 1920, bh = 1080;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xff000000);
            canvas.drawRect(0, 0, w, h, paint);
            Rect src = new Rect(), dst = new Rect();
            rects(mode, aspect, zoom, sw, sh, bw, bh, src, dst); // in the phone's pixels
            float k = (float) w / sw;
            RectF d = new RectF(dst.left * k, dst.top * k, dst.right * k, dst.bottom * k);
            canvas.save();
            canvas.clipRect(d);
            // buffer coordinates -> preview: src maps onto d
            canvas.translate(d.left, d.top);
            canvas.scale(d.width() / src.width(), d.height() / src.height());
            canvas.translate(-src.left, -src.top);
            paint.setColor(0xff3d7fd6); canvas.drawRect(0, 0, bw, bh * .55f, paint);
            paint.setColor(0xffc79a55); canvas.drawRect(0, bh * .55f, bw, bh, paint);
            paint.setColor(0xffff8a1e); canvas.drawCircle(bw / 2f, bh / 2f, 300, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(24);
            paint.setColor(0xffffffff);
            canvas.drawRect(12, 12, bw - 12, bh - 12, paint);
            canvas.drawLine(bw / 2f, 0, bw / 2f, bh, paint);
            canvas.drawLine(0, bh / 2f, bw, bh / 2f, paint);
            canvas.restore();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3);
            paint.setColor(0xff8899aa);
            canvas.drawRect(1, 1, w - 1, h - 1, paint);
        }
    }
}
