package dev.ctrnf.testapp;

import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.view.Window;

/** The pause menu over the game: the start screen's picture, letters and leaning buttons in a dialog, which has the
 *  controller's keys and Back as every other one (Popup). A press tells which button it was and closes it. */
final class GameMenu {
    private GameMenu() { }

    static void show(Context c, String title, String[] items, java.util.function.IntConsumer chosen, Runnable closed) {
        AlertDialog[] menu = {null};
        float dp = c.getResources().getDisplayMetrics().density;
        android.widget.FrameLayout all = new android.widget.FrameLayout(c);
        all.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 16 * dp); }
        });
        all.setClipToOutline(true);
        android.widget.LinearLayout list = new android.widget.LinearLayout(c);
        list.setOrientation(android.widget.LinearLayout.VERTICAL);
        list.setPadding(Math.round(22 * dp), Math.round(14 * dp), Math.round(22 * dp), Math.round(18 * dp));
        android.widget.TextView head = new android.widget.TextView(c);
        head.setText(title);
        head.setTextColor(Look.GOLD);
        head.setTextSize(24);
        head.setGravity(android.view.Gravity.CENTER);
        Look.title(head);
        list.addView(head);
        for (int i = 0; i < items.length; ++i) {
            int which = i;
            android.widget.Button b = new android.widget.Button(c);
            b.setText(items[i]);
            Look.menu(b, 19);
            b.setTextColor(i == 0 ? Look.INK : Look.SKY);
            b.setBackground(i == 0 ? Look.slant(c, Look.ICE_TOP, Look.ICE, Look.WHITE, false) : Look.slant(c, Look.TILE_TOP, Look.TILE, 0xff6fa8e6, false));
            b.setStateListAnimator(null);
            b.setOnClickListener(v -> { chosen.accept(which); if (menu[0] != null) menu[0].dismiss(); });
            if (i == 0) b.setFocusedByDefault(true);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, Math.round(52 * dp));
            lp.topMargin = Math.round(8 * dp);
            list.addView(b, lp);
        }
        PadFocus.frame(list, () -> { });
        android.widget.ScrollView scroll = new android.widget.ScrollView(c); // a low screen or large letters
        scroll.addView(list);
        // The picture takes the size of the list, it does not ask for one.
        all.addView(new PanelBack(c, false), new android.widget.FrameLayout.LayoutParams(-1, -1));
        all.addView(scroll, new android.widget.FrameLayout.LayoutParams(-1, -2));
        menu[0] = new Popup(c).setView(all).setOnDismissListener(d -> closed.run()).show();
        Window w = menu[0].getWindow();
        if (w == null) return;
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); // the menu has its own edge
        w.setLayout(Math.round(380 * dp), -2);
    }
}
