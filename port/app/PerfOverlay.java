package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.Map;

/** The monitor's panel over the picture (BB_PERF=1; BB_PERF_OVERLAY=0 leaves it out). A plain Android view drawn
 *  by the app's own UI thread once a second: nothing is added to the game's Vulkan work.
 *  Drag: move. Tap: short or detailed. Double tap: hide to a small "perf" tag (tap the tag to show it again).
 *  Long press: text size (3 steps). adb: --es command "overlay on|off|short|detail". */
final class PerfOverlay extends TextView {
    private static final String NA = "N/A";
    private final Monitor monitor;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean detail, hidden;
    private int size = 1;
    private float downX, downY, startX, startY;
    private boolean dragged;
    private final GestureDetector gestures;

    PerfOverlay(Context c, Monitor m) {
        super(c);
        monitor = m;
        setTypeface(Typeface.MONOSPACE);
        setTextColor(0xffe8f0e8);
        setBackgroundColor(0x99000000);
        int pad = (int) (4 * getResources().getDisplayMetrics().density);
        setPadding(pad * 2, pad, pad * 2, pad);
        setTextDirection(TEXT_DIRECTION_LTR);
        applySize();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
        lp.gravity = android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL;
        setLayoutParams(lp);
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { if (hidden) hidden = false; else detail = !detail; refresh(); return true; }
            @Override public boolean onDoubleTap(MotionEvent e) { hidden = !hidden; refresh(); return true; }
            @Override public void onLongPress(MotionEvent e) { if (!dragged) { size = (size + 1) % 3; applySize(); } }
        });
        ui.post(this::tick);
    }
    private void applySize() { setTextSize(new float[] {7, 9, 12}[size]); }

    void command(String what) {
        switch (what) {
            case "on": hidden = false; setVisibility(VISIBLE); break;
            case "off": setVisibility(GONE); break;
            case "short": detail = false; hidden = false; break;
            case "detail": detail = true; hidden = false; break;
        }
        refresh();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        gestures.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: downX = e.getRawX(); downY = e.getRawY(); startX = getTranslationX(); startY = getTranslationY(); dragged = false; break;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (Math.abs(dx) + Math.abs(dy) > 20) dragged = true;
                if (dragged) { setTranslationX(startX + dx); setTranslationY(startY + dy); }
                break;
        }
        return true; // touches on the panel do not reach the buttons under it
    }

    private void tick() {
        refresh();
        if (getParent() != null || !isAttachedToWindow()) ui.postDelayed(this::tick, 1000);
    }
    private String g(String k) { String v = monitor.now.get(k); return v == null ? NA : v; }

    private void refresh() {
        if (hidden) { setText("perf"); return; }
        Map<String, String> n = monitor.now;
        String temp = g("hottest");
        if (!detail) {
            setText("FPS " + g("fps") + " | " + g("frame_ms") + "ms | CPU " + g("game_cpu") + "% | GPU " + g("gpu_mhz") + "MHz " + g("gpu_busy")
                + "% | cpu-* " + g("cpu_zones") + "C | kgsl " + g("kgsl_temp") + "C | bat " + g("battery_c") + "C | RSS " + g("rss_mb") + "MB");
            return;
        }
        StringBuilder s = new StringBuilder();
        s.append("FPS ").append(g("fps")).append("  frame avg ").append(g("frame_ms")).append(" ms, max ").append(g("frame_ms_max")).append(" ms\n");
        s.append("pacing ").append(g("pacing")).append('\n');
        s.append("CPU MHz ").append(g("cpu_mhz")).append("  gov ").append(g("cpu_governor")).append("  use ").append(g("cpu_use")).append("%\n");
        s.append("game ").append(g("game_cpu")).append("% of a core; threads ").append(g("threads")).append('\n');
        s.append("GPU ").append(g("gpu_mhz")).append(" MHz, busy ").append(g("gpu_busy")).append("%, draws/frame ").append(g("draws_frame")).append('\n');
        s.append("thermal status ").append(g("thermal_status")).append(", headroom ").append(g("headroom")).append(", battery ").append(g("battery_c")).append(" C\n");
        s.append("zones (raw names): cpu-* max ").append(g("cpu_zones")).append(" C, gpuss-* max ").append(g("gpuss_zones")).append(" C, skin-msm-therm ").append(g("skin"))
         .append(" C; kgsl temp ").append(g("kgsl_temp")).append(" C; hottest ").append(temp).append('\n');
        s.append("RSS ").append(g("rss_mb")).append(" MB, PSS ").append(g("pss_mb")).append(" MB, Vulkan ").append(g("vulkan_mb")).append(" MB, RAM ").append(g("ram")).append('\n');
        s.append("session ").append(monitor.dir.getName());
        setText(s);
    }
}
