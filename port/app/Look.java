package dev.ctrnf.testapp;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.TextView;

/** How the start screen looks: a race game's menu. Navy glass panels with golden edges over the track (TrackView),
 *  leaning buttons and bold leaning letters. Everything is drawn here; nothing is taken from the game. */
final class Look {
    private Look() { }
    static final int WHITE = 0xffffffff, GREY = 0xffb9c6de, WARN = 0xffffc46b, GOOD = 0xff8fe3a0, BAD = 0xffff9c94,
        NIGHT = 0xff081230, GOLD = 0xffffb81f, ORANGE = 0xffff7a14, EDGE = 0xffe0a83a, STEEL = 0xff4a669e,
        PANEL_TOP = 0xf0142a5c, PANEL = 0xf00b1a40, INNER = 0xf0081230, BUTTON_TOP = 0xff213c78, BUTTON = 0xff1b3268, RAIL = 0xf0081433,
        TILE_TOP = 0xf4274a8c, TILE = 0xf41c3a74, SKY = 0xffb4dcff, INK = 0xff0b3f73, ICE_TOP = 0xffffffff, ICE = 0xffbfe0fa; // the main menu: blue buttons with light blue letters, the chosen one white with dark blue ones

    /** A panel: navy glass with a golden edge. */
    static GradientDrawable panel(float dp) { return glass(PANEL_TOP, PANEL, 14 * dp, Math.max(1, Math.round(1.2f * dp)), (EDGE & 0xffffff) | 0x99000000); }
    /** A part of a panel, a step darker with a blue edge. */
    static GradientDrawable inner(float dp) { return glass(INNER, INNER, 11 * dp, Math.max(1, Math.round(dp)), STEEL); }
    static GradientDrawable glass(int top, int bottom, float radius, int stroke, int edge) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {top, bottom});
        g.setCornerRadius(radius);
        g.setStroke(stroke, edge);
        return g;
    }
    static Drawable pressed(Drawable under, Drawable mask) { // lights up under a finger only: the focus has its frame
        return new RippleDrawable(new ColorStateList(new int[][] {{android.R.attr.state_pressed}, {}}, new int[] {0x55ffffff, 0}), under, mask);
    }
    /** What goes round the item that has the focus: white with a golden glow, leaning where the item leans. */
    static Drawable focus(android.view.View v, float dp) {
        Drawable b = v.getBackground();
        RippleDrawable r = b instanceof RippleDrawable ? (RippleDrawable) b : null; // Android's own choices and switches have one without layers
        if (r != null && r.getNumberOfLayers() > 0 && r.getDrawable(0) instanceof Slant) return ((Slant) r.getDrawable(0)).focus();
        return new android.graphics.drawable.LayerDrawable(new Drawable[] {ring(8 * dp, 14 * dp, 0x40ffb81f), ring(5 * dp, 12 * dp, 0x80ffb81f), ring(2.5f * dp, 10 * dp, WHITE)});
    }
    private static Drawable ring(float stroke, float radius, int color) { return glass(0, 0, radius, Math.round(stroke), color); }
    static Drawable button(float dp) {
        GradientDrawable shape = glass(WHITE, WHITE, 10 * dp, 0, 0);
        return pressed(glass(BUTTON_TOP, BUTTON, 10 * dp, Math.max(1, Math.round(dp)), STEEL), shape);
    }
    static Drawable chosen(float dp, float radius) { return glass(0xffffd04a, ORANGE, radius * dp, 0, 0); }

    static final String LATIN = "Bangers-Regular.ttf", ARABIC = "Lalezar-Regular.ttf";
    private static final java.util.Map<String, Typeface> FONTS = new java.util.HashMap<>();
    /** The titles' letters: Bangers for Latin, Lalezar where there is Arabic (both SIL Open Font License, licenses/third-party). null for a text
     *  they have not every letter of (Russian, Chinese, Japanese, Korean), which would be set in two styles. */
    static Typeface letters(Context c, String text) {
        String name = font(text);
        if (name == null) return null;
        try { return FONTS.computeIfAbsent(name, n -> Typeface.createFromAsset(c.getAssets(), "fonts/" + n)); }
        catch (RuntimeException e) { return null; }
    }
    static String font(String text) {
        boolean arabic = false;
        for (int i = 0, x; i < text.length(); i += Character.charCount(x)) {
            x = text.codePointAt(i);
            Character.UnicodeScript s = Character.UnicodeScript.of(x);
            if (s == Character.UnicodeScript.ARABIC) arabic = true;
            else if (s != Character.UnicodeScript.LATIN && s != Character.UnicodeScript.COMMON && s != Character.UnicodeScript.INHERITED) return null;
        }
        return arabic ? ARABIC : LATIN;
    }
    /** The letters of a menu button one by one a little higher or lower and more or less leaning, as if painted by hand. Joined letters
     *  (Arabic) and other scripts are left as they are. */
    static CharSequence lively(CharSequence text, int end) {
        if (!LATIN.equals(font(text.toString()))) return text;
        android.text.SpannableString s = new android.text.SpannableString(text);
        for (int i = 0; i < end; ++i) {
            if (!Character.isLetter(text.charAt(i))) continue;
            float up = lift(i), lean = .03f * ((i * 5 + 1) % 3 - 1); // the font leans by itself
            s.setSpan(new android.text.style.MetricAffectingSpan() {
                @Override public void updateMeasureState(android.text.TextPaint p) { updateDrawState(p); }
                @Override public void updateDrawState(android.text.TextPaint p) { p.baselineShift -= Math.round(up * p.getTextSize()); p.setTextSkewX(lean); }
            }, i, i + 1, 0);
        }
        return s;
    }
    /** How much higher letter i stands, in parts of its size. */
    static float lift(int i) { return new float[] {0, .035f, -.02f, .025f, -.03f}[i % 5]; }

    /** Bold and leaning, as on a race game's menu. */
    static void title(TextView t) {
        Typeface own = letters(t.getContext(), t.getText().toString());
        t.setTypeface(own != null ? own : Typeface.create("sans-serif-black", Typeface.BOLD));
        boolean latin = own != null && LATIN.equals(font(t.getText().toString())); // Bangers leans by itself, and its letters stand close
        t.getPaint().setTextSkewX(latin ? 0 : own != null ? -.1f : -.16f);
        t.setLetterSpacing(latin ? .07f : 0);
        t.setShadowLayer(3 * t.getResources().getDisplayMetrics().density, 0, 1.5f * t.getResources().getDisplayMetrics().density, 0xcc000820);
    }

    /** A button, switch or heading of the menus over the game: the start screen's letters, without the titles' shadow. */
    static void menu(TextView t, int size) {
        title(t);
        t.setShadowLayer(0, 0, 0, 0);
        t.setAllCaps(false);
        t.setTextSize(size + (LATIN.equals(font(t.getText().toString())) ? 1 : 0)); // Bangers is narrow
    }

    /** A leaning button of the main menu: its two sides slope as the letters on it do. The large one glows. */
    static final class Slant extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG), shine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path(), gloss = new Path();
        private final int top, bottom;
        private final float dp;
        private final boolean glow;
        private float in; // how far the shape stays inside the item's own edges
        Slant(int top, int bottom, int edge, float dp, boolean glow) {
            this.top = top; this.bottom = bottom; this.dp = dp; this.glow = glow;
            in = (glow ? 5 : 1.5f) * dp;
            this.edge.setStyle(Paint.Style.STROKE);
            this.edge.setColor(edge);
            this.edge.setStrokeWidth((glow ? 2.5f : 1.6f) * dp);
            this.edge.setStrokeJoin(Paint.Join.ROUND);
            fill.setPathEffect(new android.graphics.CornerPathEffect(8 * dp));
            this.edge.setPathEffect(new android.graphics.CornerPathEffect(8 * dp));
        }
        /** The same shape empty, with a white edge that glows. */
        Slant focus() {
            Slant s = new Slant(0, 0, WHITE, dp, true);
            s.in = in;
            s.edge.setStrokeWidth(3 * dp);
            s.empty = true;
            return s;
        }
        private boolean empty;
        /** How far the top edge stands to the right of the bottom one. */
        static float lean(float h, float dp) { return Math.min(h * .22f, 16 * dp); }
        private void path(Path p, float l, float t, float r, float b) {
            float lean = lean(b - t, dp);
            p.rewind();
            p.moveTo(l + lean, t); p.lineTo(r, t); p.lineTo(r - lean, b); p.lineTo(l, b); p.close();
        }
        @Override protected void onBoundsChange(android.graphics.Rect b) {
            path(shape, b.left + in, b.top + in, b.right - in, b.bottom - in);
            fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
            float mid = b.top + b.height() * .46f, h = b.height() - 2 * in, lean = lean(h, dp), at = (mid - b.top - in) / h * lean, e = 3 * dp;
            gloss.rewind();
            gloss.moveTo(b.left + in + lean + e, b.top + in + e); gloss.lineTo(b.right - in - e, b.top + in + e);
            gloss.lineTo(b.right - in - at - e, mid); gloss.lineTo(b.left + in + lean - at + e, mid); gloss.close();
            shine.setShader(new LinearGradient(0, b.top, 0, mid, glow ? 0x66ffffff : 0x26ffffff, 0x00ffffff, Shader.TileMode.CLAMP));
        }
        @Override public void draw(Canvas c) {
            if (glow) for (int i = 3; i >= 1; --i) { // rings that fade outwards
                float w = edge.getStrokeWidth();
                int was = edge.getColor();
                edge.setStrokeWidth(i * 3.2f * dp);
                edge.setColor(empty ? 0x60ffb81f : 0x30ffb81f);
                c.drawPath(shape, edge);
                edge.setStrokeWidth(w);
                edge.setColor(was);
            }
            if (!empty) { c.drawPath(shape, fill); c.drawPath(gloss, shine); }
            c.drawPath(shape, edge);
        }
        @Override public void getOutline(Outline o) { o.setConvexPath(shape); }
        @Override public void setAlpha(int a) { fill.setAlpha(a); edge.setAlpha(a); shine.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { fill.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
    static Drawable slant(Context c, int top, int bottom, int edge, boolean glow) {
        float dp = c.getResources().getDisplayMetrics().density;
        return pressed(new Slant(top, bottom, edge, dp, glow), new Slant(WHITE, WHITE, WHITE, dp, glow));
    }

    /** Contrast of two opaque colours after WCAG 2 (1 to 21), and a translucent colour laid over another: the texts must stay readable over the brightest track. */
    static double contrast(int a, int b) { double x = light(a) + .05, y = light(b) + .05; return Math.max(x, y) / Math.min(x, y); }
    private static double light(int c) { return .2126 * lin(c >> 16 & 255) + .7152 * lin(c >> 8 & 255) + .0722 * lin(c & 255); }
    private static double lin(int v) { double s = v / 255.0; return s <= .03928 ? s / 12.92 : Math.pow((s + .055) / 1.055, 2.4); }
    static int over(int top, int under) {
        int a = top >>> 24, out = 0xff000000;
        for (int s = 0; s <= 16; s += 8) out |= ((top >> s & 255) * a + (under >> s & 255) * (255 - a)) / 255 << s;
        return out;
    }
}
