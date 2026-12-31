package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.Collections;

/** The quick settings over the running game, opened by a swipe inward from the right edge. The game goes on.
 *  Android sends each finger to the view it landed on (split touches), so the edge and the panel are views of their
 *  own and take only their own finger: a stick or button held by another finger stays held. The edge leaves a finger
 *  that lands on a touch control to that control. */
final class QuickPanel {
    interface Host {
        boolean ready(); // the game runs and no menu is open
        void touchView(int view); // Controls.ALL, DRIVE, NOTHING
        void auto(boolean on); // auto-accelerate
        boolean indicators();
        void indicators(boolean on);
        boolean reading(String key);
        void reading(String key, boolean on);
        Quality.Health room(); // the room and its players; null: no room
        Friends friends(); // null: no online start
        boolean choice(String key); // a setting of the app that is on or off
        void choice(String key, boolean on);
        PerfOverlay overlay(); // null: the game was started without the measurement panel
        java.util.Properties settings(); // the app's
        boolean canTilt(); // the phone has the sensor
        void tilt(String key, String value); // a setting of Tilt.java, at once
        float tiltNow(); // the angle now, NaN: not known
        float volume();
        void volume(float v);
    }

    /** Width of the strip that starts the swipe, and of the part of the edge where Android's own back swipe is off. */
    static final int EDGE = 16, NO_BACK = 48;
    private final Context context;
    private final FrameLayout root;
    private final Controls controls;
    private final Host host;
    private ScrollView panel;
    private FrameLayout shell; // the panel and the picture behind it

    QuickPanel(Context c, FrameLayout root, Controls controls, Host host) {
        context = c;
        this.root = root;
        this.controls = controls;
        this.host = host;
        controls.onSwipe(dp(EDGE), new EdgeSwipe(dp(45), dp(90)), () -> { if (panel == null && host.ready()) open(); });
        root.addView(new Edge(c), new FrameLayout.LayoutParams(dp(EDGE), -1, Gravity.RIGHT));
        // With gesture navigation the same swipe is Android's Back, which would open the pause menu. Back still works
        // from the left edge.
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
            root.setSystemGestureExclusionRects(Collections.singletonList(new Rect(r - l - dp(NO_BACK), 0, r - l, b - t))));
    }
    private int dp(float v) { return Math.round(v * context.getResources().getDisplayMetrics().density); }

    private final class Edge extends View {
        private final EdgeSwipe swipe = new EdgeSwipe(dp(45), dp(90));
        Edge(Context c) { super(c); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX() + getLeft(), y = e.getY() + getTop();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (panel != null || !host.ready() || controls.hits(x, y)) return false; // goes to the view below
                    swipe.down(x, y);
                    break;
                case MotionEvent.ACTION_MOVE: if (swipe.move(x, y)) open(); break;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: swipe.end(); break;
            }
            return true;
        }
    }

    boolean isOpen() { return panel != null; }
    void close() {
        if (panel == null) return;
        root.removeView(shell);
        shell = null;
        panel = null;
    }

    private void label(LinearLayout box, String text, int size) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(Look.WHITE);
        if (size >= 14) { // a heading; the smaller ones are explanations, in the phone's own letters
            Look.title(t);
            t.setTextColor(Look.GOLD);
            t.setTextSize(size >= 16 ? 23 : 17);
        }
        t.setPadding(dp(8), dp(size >= 14 ? 10 : 6), dp(8), dp(4));
        box.addView(t);
    }
    /** The start screen's leaning blue button. */
    private Button looks(Button b, String text) {
        b.setText(text);
        Look.menu(b, 16);
        b.setTextColor(Look.SKY);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(44));
        b.setMinimumHeight(dp(44));
        b.setPadding(dp(14), dp(4), dp(14), dp(4));
        b.setBackground(Look.slant(context, Look.TILE_TOP, Look.TILE, 0xff6fa8e6, false));
        return b;
    }
    private Button add(LinearLayout box, Button b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(5);
        box.addView(b, lp);
        return b;
    }
    private android.widget.Switch toggle(LinearLayout box, String text, boolean on, java.util.function.Consumer<Boolean> set) {
        android.widget.Switch s = new android.widget.Switch(context);
        s.setText(text);
        Look.menu(s, 16);
        s.setTextColor(Look.WHITE);
        s.setPadding(dp(8), dp(8), dp(8), dp(8));
        s.setChecked(on);
        s.setOnCheckedChangeListener((v, to) -> set.accept(to));
        box.addView(s, new LinearLayout.LayoutParams(-1, -2));
        return s;
    }

    /** The readings as buttons, two in a row: golden is shown. What is touched is seen at once on the card. */
    private void chips(LinearLayout box, String[] keys) {
        LinearLayout row = null;
        for (int i = 0; i < keys.length; ++i) {
            if (i % 2 == 0) {
                row = new LinearLayout(context);
                row.setBaselineAligned(false); // two kinds of letters in one row
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = dp(4);
                box.addView(row, lp);
            }
            String key = keys[i];
            Button b = looks(new Button(context), Readings.label(key));
            b.setSingleLine(true);
            paint(b, key, host.reading(key));
            b.setOnClickListener(v -> { boolean to = !host.reading(key); host.reading(key, to); paint(b, key, to); });
            row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }
    private void paint(Button b, String key, boolean on) {
        golden(b, on);
        b.setContentDescription(Readings.name(key) + ": " + (on ? L.t("تعمل", "On") : L.t("متوقفة", "off")));
    }
    /** The chosen one of several buttons is golden. */
    private void golden(Button b, boolean on) {
        b.setTextColor(on ? Look.NIGHT : Look.SKY);
        b.setSelected(on);
        b.setBackground(on ? Look.slant(context, 0xffffe45c, Look.GOLD, 0xfffff6c8, false) : Look.slant(context, Look.TILE_TOP, Look.TILE, 0xff6fa8e6, false));
    }
    /** Which readings are over the game: first in the panel, so that a swipe and a touch are enough. */
    private void overGame(LinearLayout box) {
        LinearLayout more = new LinearLayout(context);
        more.setOrientation(LinearLayout.VERTICAL);
        boolean on = host.indicators();
        more.setVisibility(on ? View.VISIBLE : View.GONE);
        toggle(box, L.t("إظهار القراءات", "Show the readings"), on, to -> { host.indicators(to); more.setVisibility(to ? View.VISIBLE : View.GONE); });
        box.addView(more, new LinearLayout.LayoutParams(-1, -2));
        chips(more, new String[] {"cpu", "gpu", "use", "clock", "fps", "battery", "skin", "thermal", "ram", "game"});
        label(more, L.t("اسحب لوحة القراءات إلى أي مكان على الشاشة.", "Drag the readings to any place on the screen."), 12);
        button(more, Readings.title(1), this::readings);
    }

    private void button(LinearLayout box, String text, Runnable action) {
        add(box, looks(new Button(context), text)).setOnClickListener(v -> { close(); action.run(); });
    }

    /** The connection's own readings, which are there in rooms only. */
    private void readings() {
        LinearLayout box = begin();
        if (box == null) return;
        label(box, Readings.title(1), 16);
        button(box, L.t("إغلاق", "Close"), () -> {});
        for (String key : Readings.NET) toggle(box, Readings.name(key), host.reading(key), to -> host.reading(key, to));
        show(box);
    }

    // ---- friends and room on RyuNET (Friends.java) ----
    static final String HIDDEN = "ryunet_hidden", CLOSED = "ryunet_closed";
    /** Opened by the player, also from a note about an invitation. Looked at again twice a second, drawn again only when something changed. */
    void friends() {
        close();
        Friends f = host.friends();
        LinearLayout box = f == null ? null : begin();
        if (box == null) return;
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        box.addView(list);
        show(box);
        String[] shown = {null};
        Runnable[] again = {null};
        again[0] = () -> {
            if (panel == null || box.getParent() != panel) return;
            f.send();
            Friends.View v = f.read();
            if (!v.text.equals(shown[0])) { shown[0] = v.text; list.removeAllViews(); friends(list, f, v); }
            list.postDelayed(again[0], 500);
        };
        again[0].run();
    }
    private void friends(LinearLayout box, Friends f, Friends.View v) {
        label(box, L.t("الأصدقاء والغرفة", "Friends and room"), 16);
        button(box, L.t("إغلاق", "Close"), () -> {});
        if (v.state == Friends.OFF || v.state == Friends.WAITING) { label(box, L.t("جارٍ الاتصال بالخادم… ادخل اللعب عبر الشبكة من قائمة اللعبة أولًا.", "Connecting to the server… Open online play in the game's own menu first."), 13); return; }
        if (v.state == Friends.REFUSED) { label(box, L.t("لم يقبل الخادم هذا الاسم.", "The server did not accept this name."), 13); return; }
        if (v.state == Friends.UNREACHABLE) label(box, "⚠ " + L.t("الخادم لا يجيب. يُعاد الاتصال…", "The server is not answering. Trying again…"), 13);
        String result = result(v);
        if (!result.isEmpty()) label(box, result, 13);
        for (String n : v.invited) button(box, L.t("ادخل غرفة ", "Join the room of ") + L.ltr(n), () -> f.ask("join " + n));
        for (String n : v.incoming) stay(box, L.t("طلب صداقة: ", "Friend request: ") + L.ltr(n), () ->
            choose(n, new String[] {L.t("قبول", "Accept"), L.t("رفض", "Decline")}, new String[] {"accept", "decline"}, f));
        room(box, f, v);
        label(box, L.t("الأصدقاء", "Friends"), 14);
        if (v.friends.isEmpty()) label(box, L.t("لا يوجد أصدقاء بعد.", "No friends yet."), 13);
        for (int pass = 1; pass >= 0; --pass) for (Friends.Friend one : v.friends) { // who is online comes first
            if (one.online != (pass == 1)) continue;
            String is = !one.online ? L.t("غير متصل", "Offline") : one.room() ? L.t("في غرفة ", "In a room ") + L.ltr(one.players + "/" + one.max) + (one.closed ? " " + L.t("(مغلقة)", "(closed)") : "") : L.t("متصل", "Online");
            stay(box, (one.online ? "● " : "○ ") + L.ltr(one.name) + " — " + is, () -> {
                java.util.List<String> say = new java.util.ArrayList<>(), ask = new java.util.ArrayList<>();
                if (one.room() && !one.closed) { say.add(L.t("ادخل غرفته", "Join their room")); ask.add("join"); }
                if (one.online) { say.add(L.t("ادعه إلى غرفتك", "Invite to your room")); ask.add("invite"); }
                say.add(L.t("حذف من الأصدقاء", "Remove from friends")); ask.add("remove");
                choose(one.name, say.toArray(new String[0]), ask.toArray(new String[0]), f);
            });
        }
        for (String n : v.outgoing) label(box, L.t("بانتظار قبول ", "Waiting for ") + L.ltr(n), 13);
        stay(box, L.t("إضافة صديق", "Add a friend"), () -> find(f));
        if (!v.query.isEmpty()) {
            label(box, L.t("نتائج البحث: ", "Search results: ") + L.ltr(v.query), 13);
            if (v.searching) label(box, L.t("جارٍ البحث…", "Searching…"), 13);
            else if (v.found.isEmpty()) label(box, L.t("لا يوجد لاعب بهذا الاسم.", "No player has this name."), 13);
            for (Friends.Found p : v.found) {
                if (p.relation.equals("none")) stay(box, "＋ " + L.ltr(p.name), () -> f.ask("request " + p.name));
                else label(box, L.ltr(p.name) + " — " + (p.relation.equals("friend") ? L.t("صديق", "Friend") : p.relation.equals("sent") ? L.t("أُرسل الطلب", "Request sent") : L.t("طلب صداقتك", "Asked to be your friend")), 13);
            }
        }
        toggle(box, L.t("الظهور غير متصل للأصدقاء", "Appear offline to friends"), HIDDEN, "hidden", f);
    }
    /** For the host: who may come in, and sending someone out. */
    private void room(LinearLayout box, Friends f, Friends.View v) {
        if (!v.host) return;
        label(box, L.t("غرفتك", "Your room"), 14);
        toggle(box, L.t("مغلقة: لا يدخل إلا من تدعوه", "Closed: only players you invite"), CLOSED, "closed", f);
        if (v.members.isEmpty()) label(box, L.t("لتلعبوا معًا افتح Private Match في اللعبة أولًا ثم ادعُ. لا يستطيع أحد الدخول وأنت في القائمة الرئيسية.", "To play together, open Private Match in the game first, then invite. Nobody can join while you are in the main menu."), 13);
        for (String n : v.members) stay(box, L.ltr(n), () -> choose(n, new String[] {L.t("إخراج من الغرفة", "Remove from the room")}, new String[] {"kick"}, f));
    }
    private void toggle(LinearLayout box, String text, String key, String order, Friends f) {
        toggle(box, text, host.choice(key), to -> { host.choice(key, to); f.ask(order + (to ? " 1" : " 0")); });
    }
    /** What became of the last order, in the server's word. */
    private static String result(Friends.View v) {
        String who = v.who.isEmpty() ? "" : " " + L.ltr(v.who);
        switch (v.result) {
            case "": case "removed": case "declined": case "friends": return "";
            case "sent": return "✓ " + L.t("أُرسل الطلب", "Request sent") + who;
            case "invited": return "✓ " + L.t("أُرسلت الدعوة", "Invitation sent") + who;
            default: return "⚠ " + L.t("لم يتم الطلب: ", "Not done: ") + L.ltr(v.result) + who; // the server's own word
        }
    }
    private void choose(String who, String[] say, String[] ask, Friends f) {
        new Popup(context).setTitle(L.ltr(who)).setItems(say, (d, i) -> f.ask(ask[i] + " " + who)).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    private void find(Friends f) {
        android.widget.EditText field = new android.widget.EditText(context);
        field.setSingleLine(true);
        field.setTextDirection(View.TEXT_DIRECTION_LTR);
        field.setHint(L.t("اسم اللاعب أو جزء منه", "The player's name or a part of it"));
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
        field.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(16)});
        new Popup(context).setTitle(L.t("إضافة صديق", "Add a friend")).setView(field)
            .setPositiveButton(L.t("بحث", "Search"), (d, w) -> {
                String name = PlayerName.clean(field.getText().toString());
                if (name.length() >= 2 && Friends.name(name)) f.ask("search " + name);
                else android.widget.Toast.makeText(context, L.t("اكتب حرفين إنجليزيين على الأقل.", "Type at least 2 English letters."), android.widget.Toast.LENGTH_LONG).show();
            }).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    /** A button that leaves the panel open. */
    private void stay(LinearLayout box, String text, Runnable action) {
        add(box, looks(new Button(context), text)).setOnClickListener(v -> action.run());
    }

    /** In a room: everyone else in it with the signal bars and the ping, best first, kept current while the panel is open. */
    private void players(LinearLayout box) {
        if (host.room() == null) return;
        label(box, L.t("اللاعبون والبنق", "Players and ping"), 14);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        box.addView(list);
        list(list);
        Runnable[] again = {null};
        again[0] = () -> { if (panel == null || box.getParent() != panel) return; list(list); list.postDelayed(again[0], 1000); };
        list.postDelayed(again[0], 1000);
    }
    private void list(LinearLayout list) {
        list.removeAllViews();
        Quality.Health h = host.room();
        if (h == null || h.lost()) { label(list, "⚠ " + L.t("لا يوجد اتصال", "No connection"), 13); return; }
        if (h.ways.isEmpty()) { label(list, L.t("بانتظار لاعب آخر.", "Waiting for another player."), 13); return; }
        for (Quality.Way w : h.sorted()) {
            LinearLayout row = new LinearLayout(context);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); // names and numbers are Latin
            row.setPadding(dp(12), dp(5), dp(12), dp(5));
            TextView name = new TextView(context), ping = new TextView(context);
            name.setText(w.name);
            name.setTextColor(w.playing ? 0xffffffff : 0xff9aa7b5); // grey: in the room, not in the game yet
            name.setTextSize(14);
            name.setSingleLine(true);
            ping.setText(Indicators.way(h, w, dp(11)));
            ping.setTextSize(14);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(ping);
            list.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    void open() {
        LinearLayout box = begin();
        if (box == null) return;
        label(box, L.t("القائمة السريعة", "Quick settings"), 16);
        button(box, L.t("إغلاق", "Close"), () -> {});
        touch(box);
        players(box);
        if (host.friends() != null) button(box, L.t("الأصدقاء والغرفة", "Friends and room"), this::friends);
        overGame(box);
        label(box, L.t("مستوى صوت اللعبة", "Game volume"), 14);
        SeekBar volume = new SeekBar(context);
        volume.setMax(100);
        volume.setProgress(Math.round(host.volume() * 100));
        volume.setContentDescription(L.t("مستوى صوت اللعبة", "Game volume"));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) { if (user) host.volume(value / 100f); }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        volume.setProgressTintList(android.content.res.ColorStateList.valueOf(Look.GOLD));
        volume.setThumbTintList(android.content.res.ColorStateList.valueOf(Look.GOLD));
        box.addView(volume);
        tilt(box);
        PerfOverlay overlay = host.overlay();
        if (overlay != null) {
            button(box, L.t("لوحة القياس: سطر واحد", "Measurement panel: one line"), () -> overlay.choose(PanelLayout.LINE));
            button(box, L.t("لوحة القياس: عرض مختصر", "Measurement panel: compact"), () -> overlay.choose(PanelLayout.SHORT));
            button(box, L.t("لوحة القياس: عرض تفصيلي", "Measurement panel: detailed"), () -> overlay.choose(PanelLayout.DETAIL));
            if (overlay.getVisibility() == View.VISIBLE) {
                button(box, L.t("نقل لوحة القياس إلى الزاوية التالية", "Move measurement panel to the next corner"), overlay::nextCorner);
                button(box, L.t("إخفاء لوحة القياس", "Hide measurement panel"), () -> overlay.command("off"));
            }
        } else label(box, L.t("لوحة القياس ورسم زمن الإطار: فعّلها من صفحة «الرسوم والأداء»، ثم أعد تشغيل اللعبة.",
            "Measurement panel and frame-time graph: turn it on under Graphics & Performance, then restart the game."), 12);
        label(box, L.t("هذه تتغير فورًا. أما الدقة وضبابية الحركة وحد الإطارات والمودات ووضع العرض وتعريف الرسوم فتُغيَّر من التطبيق قبل تشغيل اللعبة.",
            "These change at once. Resolution, motion blur, frame limit, mods, display mode and GPU driver are changed in the app before starting the game."), 12);
        show(box);
    }

    /** How much of the touch controls is shown, and whether ✕ is pressed without a finger (Controls.auto). */
    private void touch(LinearLayout box) {
        label(box, L.t("الأزرار أثناء السباق", "Buttons during a race"), 14);
        int[] views = {Controls.DRIVE, Controls.ALL, Controls.NOTHING};
        Button[] all = new Button[views.length];
        LinearLayout row = new LinearLayout(context);
        row.setBaselineAligned(false);
        box.addView(row, new LinearLayout.LayoutParams(-1, -2));
        Runnable marks = () -> { for (int i = 0; i < all.length; ++i) golden(all[i], views[i] == controls.view()); };
        for (int i = 0; i < views.length; ++i) {
            int to = views[i];
            all[i] = looks(new Button(context), Controls.viewShort(to));
            all[i].setOnClickListener(v -> { host.touchView(to); marks.run(); });
            if (i < 2) row.addView(all[i], new LinearLayout.LayoutParams(0, -2, 1)); else add(box, all[i]);
        }
        marks.run();
        toggle(box, L.t("تسارع تلقائي", "Auto-accelerate"), Controls.auto(host.settings()), host::auto);
    }

    /** Steering by tilting the phone (Tilt.java): on or off, how much, and which position is straight ahead. */
    private void tilt(LinearLayout box) {
        if (!host.canTilt()) return;
        java.util.Properties app = host.settings();
        LinearLayout more = new LinearLayout(context);
        more.setOrientation(LinearLayout.VERTICAL);
        more.setVisibility(Tilt.on(app) ? View.VISIBLE : View.GONE);
        toggle(box, L.t("التوجيه بميلان الهاتف", "Steer by tilting the phone"), Tilt.on(app), to -> { host.tilt(Tilt.ON, to ? "1" : "0"); more.setVisibility(to ? View.VISIBLE : View.GONE); });
        box.addView(more, new LinearLayout.LayoutParams(-1, -2));
        String title = L.t("حساسية الميلان: ", "Tilt sensitivity: ");
        Button feel = add(more, looks(new Button(context), title + Tilt.feelName(Tilt.feel(app))));
        feel.setOnClickListener(v -> {
            int next = (Tilt.feel(host.settings()) + 1) % Tilt.FULL.length;
            host.tilt(Tilt.FEEL, "" + next);
            feel.setText(title + Tilt.feelName(next));
        });
        stay(more, L.t("اجعل وضع الهاتف الآن هو الاتجاه المستقيم", "Make the phone's position now straight ahead"), () -> {
            float now = host.tiltNow();
            if (Float.isNaN(now)) return;
            host.tilt(Tilt.CENTRE, "" + now);
            android.widget.Toast.makeText(context, L.t("تم", "Done"), android.widget.Toast.LENGTH_SHORT).show();
        });
    }

    /** An empty panel to fill, null: not now. */
    private LinearLayout begin() {
        if (panel != null || !host.ready()) return null;
        controls.holdOff(); // the game goes on under the panel, and nobody watches a held button there
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(L.direction());
        int right = dp(8);
        WindowInsets insets = root.getRootWindowInsets();
        if (insets != null) right += insets.getInsets(WindowInsets.Type.displayCutout()).right;
        box.setPadding(dp(8), dp(8), right, dp(8));
        return box;
    }
    private void show(LinearLayout box) {
        ScrollView scroll = new ScrollView(context);
        scroll.setClickable(true); // a finger on the panel presses nothing under it
        scroll.addView(box);
        panel = scroll;
        shell = new FrameLayout(context);
        shell.addView(new PanelBack(context, true), new FrameLayout.LayoutParams(-1, -1));
        shell.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        root.addView(shell, new FrameLayout.LayoutParams(Math.min(dp(310), root.getWidth() / 2), -1, Gravity.RIGHT));
    }
}
