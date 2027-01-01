package dev.ctrnf.testapp;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** The Wi-Fi room's screen: open a room and show its QR code, or scan one; who is in it; start the race. The room itself is
 *  WifiSession: it goes on when this screen is gone. */
public final class WifiActivity extends Activity {
    private static final int CAMERA = 1, NOTICE = 2;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable changed = this::refresh, second = this::second;
    private FrameLayout root;
    private LinearLayout page;
    private WifiCamera camera;
    private TextView left;
    /** Each player's line on this page, to which the ping is added every second. */
    private final Map<String, TextView> rows = new java.util.HashMap<>(); private final Map<String, String> words = new java.util.HashMap<>();
    private WifiSession on;
    private String drawn = "", said = "";
    private boolean front, scanning, working, answered;
    private final Set<String> asking = new HashSet<>();
    /** The public rooms as last heard; null: not yet. */
    private java.util.List<PublicRooms.Room> rooms;
    private String roomsWhy = "", roomsKey = "";
    private boolean looking;
    private long looked = -60_000;

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private boolean wide() { return getResources().getConfiguration().screenWidthDp >= 600; }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Launcher.keepCrashes(this);
        L.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackground(Look.glass(0xff17346e, Look.NIGHT, 0, 0, 0));
        root.setLayoutDirection(L.direction());
        root.setOnApplyWindowInsetsListener((v, i) -> { android.graphics.Insets b = i.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout()); v.setPadding(b.left, b.top, b.right, b.bottom); return i; });
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().getAttributes().layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; // beside the camera too, now that no bar is there
        Bars.hide(getWindow());
        setContentView(root);
        PadFocus.frame(root, () -> { });
    }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) Bars.hide(getWindow()); }
    @Override protected void onResume() { super.onResume(); front = true; drawn = ""; service(); refresh(); second(); }
    /** Android is told of the open room (WifiService); again on each return here, in case it was refused before. */
    private void service() {
        if (WifiSession.current != null && !isFinishing()) try { WifiService.start(this); } catch (RuntimeException e) { WifiSession.log("no service: " + e.getClass().getSimpleName()); }
    }
    @Override protected void onPause() { super.onPause(); front = false; ui.removeCallbacks(second); if (camera != null) camera.stop(); }
    @Override protected void onDestroy() { super.onDestroy(); stop.set(true); follow(null); }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) { SettingsLog.touched(this, e); return super.dispatchTouchEvent(e); }
    @Override public boolean dispatchKeyEvent(KeyEvent e) { return super.dispatchKeyEvent(PadFocus.translate(e)); }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); drawn = ""; refresh(); }
    @Override public void onBackPressed() {
        if (scanning) { scan(false); return; }
        if (WifiSession.current == null) { finish(); return; }
        new Popup(this).setTitle(L.t("مغادرة الغرفة؟", "Leave the room?"))
            .setMessage(WifiSession.current.host() ? L.t("تُغلق الغرفة عند جميع اللاعبين.", "The room closes for all players.") : "")
            .setPositiveButton(L.t("مغادرة", "Leave"), (d, w) -> leave()).setNegativeButton(L.t("البقاء", "Stay"), null).show();
    }
    private void leave() {
        WifiService.stop(this);
        new Thread(() -> { WifiSession.leave(); ui.post(this::refresh); }, "wifi-leave").start();
    }
    private void follow(WifiSession s) {
        if (on == s) return;
        if (on != null) on.unwatch(changed);
        on = s;
        answered = false;
        asking.clear();
        if (s != null) s.watch(changed);
    }

    // ---- the room's changes ----
    private void second() {
        ui.removeCallbacks(second);
        if (!front) return;
        WifiSession s = WifiSession.current;
        if (left != null && s != null && s.host()) {
            long ms = s.room.codeLeft();
            left.setText(ms > 0 ? L.t("ينتهي الرمز بعد ", "The code runs out in ") + L.ltr(ms / 60_000 + ":" + String.format(java.util.Locale.US, "%02d", ms / 1000 % 60)) : L.t("انتهى الرمز. اصنع رمزًا جديدًا.", "The code has run out. Make a new one."));
            if (ms == 0 && !drawn.contains("|out")) refresh();
        }
        look(s);
        Quality.Health h = s == null || rows.isEmpty() ? null : WifiSession.health();
        if (h != null) for (Quality.Way w : h.ways) { TextView t = rows.get(w.name); String now = words.get(w.name) + (w.ping < 0 ? "" : " · " + L.ltr(w.text())); if (t != null && !now.contentEquals(t.getText())) t.setText(now); }
        ui.postDelayed(second, 1000);
    }
    /** Who is on the public server, every ten seconds while it can be seen here. */
    private void look(WifiSession s) {
        long at = android.os.SystemClock.elapsedRealtime();
        if (looking || working || scanning || s != null && (!s.open || !s.over.isEmpty()) || at - looked < 10_000 || WifiSession.relay(this, null) == null) return;
        looking = true; looked = at;
        new Thread(() -> {
            java.util.List<PublicRooms.Room> all = null; String why = "";
            try { all = WifiSession.publicRooms(this); } catch (java.io.IOException e) { why = String.valueOf(e.getMessage()); }
            final java.util.List<PublicRooms.Room> now = all; final String say = why;
            ui.post(() -> {
                looking = false;
                rooms = now; roomsWhy = say;
                StringBuilder k = new StringBuilder(say);
                if (now != null) for (PublicRooms.Room r : now) k.append(r.code, 7, 15).append(r.edition).append(r.playing).append(r.players);
                roomsKey = k.toString();
                refresh();
            });
        }, "public-list").start();
    }
    private void refresh() {
        if (isFinishing() || isDestroyed()) return;
        WifiSession s = WifiSession.current;
        follow(s);
        if (s != null && s.over.isEmpty() && front) {
            Map<String, Object> room = MiniJson.object(MiniJson.parse(s.json()));
            boolean started = MiniJson.text(room, "state").equals("started");
            if (s.host() && started && answered && !working && !s.busy()) { // back from the game: the room is open again
                for (LanRoom.Player p : s.room.players()) if (!p.host) s.room.ready(p, p.kind.equals(LanRoom.PC));
                s.room.start(false);
                started = false;
            }
            if (!started) answered = false;
            else if (!answered && !s.busy() && s.lostSince == 0) { answered = true; play(s); }
            if (s.host()) for (LanRoom.Player p : s.room.players()) if (p.asked && asking.add(p.name)) computer(s, p.name);
        }
        String now = (s == null ? "none" : s.json() + s.over + (s.lostSince != 0) + s.busy() + (s.host() ? s.room.computers() + s.room.code().substring(0, 4) + (s.room.codeLeft() == 0 ? "|out" : "") : "")) + scanning + working + said + (s == null || s.open ? roomsKey : "");
        if (now.equals(drawn) || !front) return;
        drawn = now;
        build(s);
    }
    private void computer(WifiSession s, String name) {
        new Popup(this).setTitle(L.t("حاسوب يطلب الانضمام", "A computer asks to join")).setMessage(L.ltr(name))
            .setPositiveButton(L.t("اسمح", "Allow"), (d, w) -> s.room.answer(name, true)).setNegativeButton(L.t("ارفض", "Refuse"), (d, w) -> s.room.answer(name, false))
            .setNeutralButton(L.t("اسمح دائمًا", "Always allow"), (d, w) -> computers(s, LanRoom.ALWAYS))
            .setOnCancelListener(d -> s.room.answer(name, false)).setOnDismissListener(d -> asking.remove(name)).show();
    }

    private static String computers(int how) {
        return how == LanRoom.NO ? L.t("ممنوعة", "Not allowed") : how == LanRoom.ALWAYS ? L.t("مسموحة دائمًا", "Always allowed") : L.t("اسألني أولًا", "Ask me first");
    }
    private void chooseComputers(WifiSession s) {
        int[] all = {LanRoom.ASK, LanRoom.ALWAYS, LanRoom.NO};
        CharSequence[] names = new CharSequence[all.length];
        int at = 0;
        for (int i = 0; i < all.length; ++i) { names[i] = computers(all[i]); if (all[i] == s.room.computers()) at = i; }
        new Popup(this).setTitle(L.t("الحواسيب في غرفك", "Computers in your rooms"))
            .setSingleChoiceItems(names, at, (d, w) -> { d.dismiss(); computers(s, all[w]); })
            .setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    /** For this room and, remembered, for the next ones. */
    private void computers(WifiSession s, int how) {
        s.room.computers(how);
        try { WifiSession.computers(this, how); } catch (Exception e) { said = e.getMessage() == null ? e.toString() : e.getMessage(); }
        refresh();
    }

    // ---- what the buttons do ----
    private interface Work { void run() throws Exception; }
    /** On a thread; an error is shown on this screen. */
    private void work(Work w) {
        if (working) return;
        working = true;
        said = "";
        refresh();
        new Thread(() -> {
            String why = "";
            try { w.run(); }
            catch (WifiClient.No e) { why = WifiSession.why(e.why); }
            catch (java.net.SocketTimeoutException | java.net.ConnectException | java.net.NoRouteToHostException e) { why = L.t("تعذر الوصول إلى المضيف. تأكدا أنكما على شبكة الواي فاي نفسها، وأنها لا تعزل الأجهزة (مثل شبكات الضيوف).", "The host could not be reached. Be on the same Wi-Fi, one that does not keep devices apart (as guest networks do)."); }
            catch (Exception | OutOfMemoryError e) { why = e.getMessage() == null ? e.toString() : e.getMessage(); WifiSession.log(e.getClass().getSimpleName()); }
            final String say = why;
            ui.post(() -> {
                working = false;
                said = say;
                service();
                refresh();
            });
        }, "wifi-work").start();
    }
    private void notice() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, NOTICE); // the room works without it too
    }
    private void open() { notice(); work(() -> WifiSession.open(this)); }
    /** Into the public server; before the first time, what that means. room: that one; null: wherever there are people. */
    private void enter(PublicRooms.Room room) {
        Work go = room == null ? () -> WifiSession.enter(this) : () -> WifiSession.enter(this, room);
        Runnable in = () -> { notice(); looked = -60_000; work(go); };
        if (WifiSession.publicOk(this)) { in.run(); return; }
        new Popup(this).setTitle(L.t("الخادم العام", "Public server"))
            .setMessage(L.t("ستلعب مع أشخاص لا تعرفهم. يظهر اسمك لكل من يفتح هذه الصفحة. تتصل الأجهزة مباشرة ببعضها، فيمكن لمن معك في الغرفة معرفة عنوان الإنترنت (IP) الخاص بك. لا تستعمل اسمك الحقيقي.",
                "You will play with people you do not know. Your name is shown to everyone who opens this page. The devices connect directly to each other, so those in your room can learn your internet address (IP). Do not use your real name.")
                + "\n\n" + L.t("اسمك: ", "Your name: ") + L.ltr(WifiSession.playerName(this)))
            .setPositiveButton(L.t("موافق، أدخلني", "I understand, enter"), (d, w) -> { try { WifiSession.publicAgreed(this); } catch (Exception e) { WifiSession.log("not remembered: " + e.getClass().getSimpleName()); } in.run(); })
            .setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    private void openFar() { notice(); work(() -> WifiSession.openFar(this)); }
    private void join(String text) {
        WifiClient.Link l = WifiClient.Link.of(text);
        if (l == null) { said = L.t("هذا ليس رمز غرفة من هذا التطبيق.", "This is not a room code of this app."); refresh(); return; }
        scan(false);
        if (l.service == null || l.service.equals(WifiSession.service(this))) { work(() -> WifiSession.join(this, l)); return; }
        new Popup(this).setTitle(L.t("خدمة أخرى", "Another service"))
            .setMessage(L.t("تستعمل هذه الغرفة الخدمة التالية بدل خدمة التطبيق. من يديرها يمكنه معرفة عنوان الإنترنت (IP) الخاص بك، لا ما يُرسَل. انضم فقط إن كنت تثق بمن أرسل الرمز.",
                "This room uses the service below instead of the app's. Whoever runs it can see your internet address (IP), but not what is sent. Join only if you trust the person who sent the code.") + "\n\n" + L.ltr(l.service))
            .setPositiveButton(L.t("انضم", "Join"), (d, w) -> work(() -> WifiSession.join(this, l))).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    // ---- which relay the rooms opened here use ----
    private String serviceName() { String s = WifiSession.service(this); return s == null ? L.t("خدمة التطبيق", "the app's service") : L.ltr(s); }
    private void chooseService() {
        String own = WifiClient.service(Mods.load(Launcher.appState(this)).getProperty(WifiSession.OWN, ""));
        CharSequence[] names = {L.t("خدمة التطبيق (دون أي إعداد)", "The app's service (nothing to set up)"), own == null ? L.t("خدمتي الخاصة…", "My own service…") : L.t("خدمتي الخاصة: ", "My own service: ") + L.ltr(own)};
        Popup b = new Popup(this);
        b.setTitle(L.t("خدمة غرف الإنترنت", "Service for internet rooms"));
        b.setSingleChoiceItems(names, WifiSession.service(this) == null ? 0 : 1, (d, w) -> {
            d.dismiss();
            if (w == 1 && own == null) askService(""); else use(null, w == 1);
        });
        if (own != null) b.setNeutralButton(L.t("تغيير العنوان…", "Change the address…"), (d, w) -> askService(own));
        b.setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    private void use(String own, boolean on) {
        try { WifiSession.service(this, own, on); said = ""; } catch (Exception e) { said = e.getMessage() == null ? e.toString() : e.getMessage(); }
        drawn = "";
        refresh();
    }
    private void askService(String now) {
        LinearLayout box = column();
        box.setPadding(dp(22), dp(8), dp(22), 0);
        android.widget.EditText field = new android.widget.EditText(this);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        field.setTextDirection(View.TEXT_DIRECTION_LTR);
        field.setHint("ctr-rooms.name.workers.dev");
        field.setText(now);
        box.addView(field);
        TextView note = new TextView(this);
        note.setText(L.t("عنوان خدمة وسيطة تشغّلها بنفسك. طريقة إنشائها في دليل غرف الإنترنت على GitHub. لا يحتاج أصدقاؤك إلى أي إعداد: العنوان داخل رمز الغرفة.",
            "The address of a relay you run yourself. The internet rooms guide on GitHub shows how to make one. Your friends need no setting: the address is in the room's code."));
        note.setTextSize(13);
        box.addView(note);
        android.app.AlertDialog d = new Popup(this).setTitle(L.t("خدمتي الخاصة", "My own service")).setView(box).setPositiveButton(L.t("حفظ", "Save"), null).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String s = WifiClient.service(field.getText().toString());
            if (s == null) { note.setText(L.t("هذا ليس عنوان خدمة.", "This is not a service's address.")); note.setTextColor(Look.WARN); return; }
            d.dismiss();
            work(() -> {
                if (!WifiSession.answers(s)) throw new java.io.IOException(L.t("لم تجب خدمة غرف على هذا العنوان، فلم يُحفظ: ", "No service for rooms answered at this address, so it was not saved: ") + L.ltr(s));
                ui.post(() -> use(s, true));
            });
        });
    }
    private void scan(boolean now) {
        if (now && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[] {Manifest.permission.CAMERA}, CAMERA); return; }
        scanning = now;
        said = "";
        refresh();
    }
    @Override public void onRequestPermissionsResult(int id, String[] what, int[] given) {
        if (id != CAMERA) return;
        if (given.length > 0 && given[0] == PackageManager.PERMISSION_GRANTED) scan(true);
        else { said = L.t("لا يمكن مسح الرمز دون الكاميرا. يمكنك لصق الرمز بدلًا من ذلك.", "The code cannot be scanned without the camera. You can paste it instead."); refresh(); }
    }
    private void paste() {
        ClipData c = getSystemService(ClipboardManager.class).getPrimaryClip();
        join(c == null || c.getItemCount() == 0 ? "" : String.valueOf(c.getItemAt(0).coerceToText(this)));
    }
    private String link(WifiSession s) throws LanRoom.Refused {
        return new WifiClient.Link(s.place.address, s.server.httpPort, s.room.codeKey(), WifiClient.print(s.server.modulus()), s.secret, s.service).toString();
    }
    private void play(WifiSession s) {
        if (SaveBackup.busy.get()) { said = L.t("عملية حفظ أخرى جارية", "Another save operation is running"); refresh(); return; }
        if (Game.current != null && Game.current.running()) { said = L.t("اللعبة مفتوحة. أغلقها أولًا.", "The game is open. Close it first."); refresh(); return; }
        work(() -> {
            s.prepare();
            ui.post(() -> {
                if (!front || WifiSession.current != s) { s.notLaunched(); return; } // never behind the player's back
                Properties app = Mods.load(Launcher.appState(this));
                String mode = "game WIFI=1" + (app.getProperty("pacing", "1").equals("0") ? " BB_PRESENT_PACING=0" : "") + (app.getProperty("perf", "0").equals("1") ? " BB_PERF=1" : "");
                startActivity(new Intent(this, MainActivity.class).putExtra("mode", mode));
            });
        });
    }

    // ---- drawing ----
    private void build(WifiSession s) {
        if (camera != null) { camera.stop(); camera = null; }
        left = null;
        root.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        page = column();
        page.setPadding(dp(20), dp(12), dp(20), dp(20));
        scroll.addView(page);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        TextView head = text((s == null ? OnlineStart.pageName(this) : s.open ? L.t("الخادم العام", "Public server") : s.relay != null ? L.t("غرفة عبر الإنترنت", "Internet Room") : L.t("غرفة الواي فاي", "Wi-Fi Room")).toUpperCase(L.locale()), 26, Look.WHITE);
        Look.title(head);
        LinearLayout bar = new LinearLayout(this); // the way back, as on the app's other pages
        bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText(L.ar() ? "→" : "←");
        back.setTextSize(22);
        back.setTextColor(Look.WHITE);
        back.setGravity(android.view.Gravity.CENTER);
        back.setMinWidth(dp(48)); back.setMinHeight(dp(48));
        back.setContentDescription(L.t("رجوع", "Back"));
        back.setOnClickListener(v -> onBackPressed());
        page.removeView(head);
        bar.addView(back);
        bar.addView(head, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(bar, 0);
        if (!said.isEmpty()) text(said, 14, Look.WARN);
        doingLine = null;
        if (working) { TextView t = text(doing.isEmpty() ? L.t("لحظة…", "One moment…") : doing, 14, Look.SKY); if (!doing.isEmpty()) doingLine = t; }
        if (scanning) scanner(); else if (s == null) first(); else room(s);
    }
    private void first() {
        GameInfo g = GameInfo.read(this);
        panel(() -> {
            if (g.ready()) text(L.t("اسمك: ", "Your name: ") + L.ltr(WifiSession.playerName(this)) + "  ·  " + GameInfo.regionArabic(g.region) + " " + L.ltr(g.version), 13, Look.GREY);
            else text(g.problem, 14, Look.WARN);
        });
        if (OnlineStart.edition(this)) { panel(this::ryunet); friends(); offButton(); return; } // our own rooms are the other edition's
        if (WifiSession.relay(this, null) != null) panel(() -> {
            text(L.t("الخادم العام (تجربة)", "Public server (trial)"), 17, Look.GOLD);
            text(L.t("العب مع أي شخص متصل، دون رمز.", "Play with anyone who is online, without a code."), 13, Look.GREY);
            others(g, null);
            big(L.t("ادخل الخادم العام", "Enter the public server"), v -> enter(null)).setEnabled(g.ready() && !working);
        });
        text(L.t("سباق مع أصدقاء على شبكة الواي فاي نفسها، دون إنترنت ودون خادم عام.", "Race friends on the same Wi-Fi, without the internet and without a public server."), 14, Look.WHITE);
        Button a = big(L.t("إنشاء غرفة", "Create room"), v -> open()), b = big(L.t("الانضمام بمسح الرمز", "Join: scan the code"), v -> scan(true));
        a.setEnabled(g.ready() && !working); b.setEnabled(g.ready() && !working);
        Button c = button(L.t("لصق رمز منسوخ", "Paste a copied code"), v -> paste());
        c.setEnabled(g.ready() && !working);
        text(L.t("على كل لاعب نسخته من اللعبة، من المنطقة نفسها. للغرف حفظ منفصل: حفظك الأصلي لا يُقرأ ولا يُغيَّر. المودات متوقفة في الغرفة.",
            "Every player needs their own copy of the game, of the same region. Rooms have saves of their own: your main save is neither read nor changed. Mods are off in a room."), 12, Look.GREY);
        panel(() -> {
            text(L.t("عبر الإنترنت (تجربة)", "Over the internet (trial)"), 17, Look.GOLD);
            text(L.t("لأصدقاء في مكان آخر. أنشئ غرفة وانسخ رمزها وأرسله لهم، فيلصقونه هنا. البيانات مشفّرة. تتصل الهواتف مباشرة إن أمكن، فيمكن للاعبي الغرفة معرفة عنوان الإنترنت (IP) لبعضهم، وإلا فعبر خدمة وسيطة لا تستطيع قراءتها.",
                "For friends somewhere else. Create a room, copy its code and send it to them; they paste it here. What is sent is encrypted. The phones connect directly where possible, so the room's players can learn each other's internet address (IP); otherwise it passes through a relay that cannot read it."), 13, Look.WHITE);
            Button far = big(L.t("إنشاء غرفة عبر الإنترنت", "Create internet room"), v -> openFar());
            far.setEnabled(g.ready() && !working && WifiSession.relay(this, WifiSession.service(this)) != null);
            button(L.t("الخدمة: ", "Service: ") + serviceName(), v -> chooseService()).setEnabled(!working);
        });
        if (OnlineStart.here(this)) { panel(this::ryunet); offButton(); }
        a.requestFocus();
    }
    // ---- RyuNET: turned on by the player, not open yet ----
    private String doing = "";
    private TextView doingLine;
    private final java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
    private void ryunet() {
        text(L.t("RyuNET (لم يُفتح بعد)", "RyuNET (not open yet)"), 17, Look.GOLD);
        text(L.t("أونلاين اللعبة نفسه مع لاعبي الكمبيوتر. لا يمكن اللعب به بعد: لن يتصل التطبيق به قبل أن يفتحه صاحب الخادم لأندرويد.",
            "The game's own online play, with players on computers. You cannot play on it yet: the app will not connect before the server's owner opens it for Android."), 13, Look.GREY);
        boolean on = OnlineStart.on(this), all = false;
        try { all = on && OnlineStart.parts(this).missing(OnlineStart.fetched(this)).isEmpty(); } catch (java.io.IOException e) { text(e.getMessage(), 13, Look.WARN); return; }
        if (all) text(L.t("✓ مجهّز على هذا الهاتف، وينتظر فتح الخادم.", "✓ Set up on this phone, waiting for the server to open."), 14, Look.WHITE);
        else button(on ? L.t("تنزيل الملفات الناقصة", "Download the missing files") : L.t("تجهيز الأونلاين", "Set up online play"), v -> { if (on) fetch(); else agree(); }).setEnabled(!working);
    }
    /** Turning it off is there, but small and last: not what a player comes for. turnOff() asks first. */
    private void offButton() {
        if (!OnlineStart.on(this) && !OnlineStart.kept(this)) return;
        Button off = button(L.t("إيقاف الأونلاين وحذف ملفاته", "Turn off online play and delete its files"), v -> turnOff());
        off.setTextSize(12);
        off.setTextColor(Look.GREY);
        off.setBackground(Look.glass(0, 0, dp(10), dp(1), 0x40ffffff));
        ((LinearLayout.LayoutParams) off.getLayoutParams()).topMargin = dp(28);
        off.setEnabled(!working);
    }
    /** In the RyuNET edition: what can be played today, in the app that has our own rooms. */
    private void friends() {
        panel(() -> {
            text(L.t("للعب مع أصدقائك الآن استعمل الغرف في تطبيق CTR port.", "To play with friends now, use the rooms in the CTR port app."), 14, Look.WHITE);
            button(L.t("افتح CTR port", "Open CTR port"), v -> {
                Intent other = getPackageManager().getLaunchIntentForPackage(OnlineStart.FIRST);
                try { startActivity(other != null ? other : new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Updater.PAGE))); } // not installed: where to get it
                catch (android.content.ActivityNotFoundException e) { said = Updater.PAGE; refresh(); }
            });
        });
    }
    /** What RyuNET is, before anything of it is on the phone. */
    private void agree() {
        String size;
        try { size = Saves.human(OnlineStart.parts(this).bytes()); } catch (java.io.IOException e) { said = e.getMessage(); refresh(); return; }
        new Popup(this).setTitle(L.t("أونلاين RyuNET", "RyuNET online play")).setMessage(
            "• " + L.t("غير رسمي: لا علاقة له ولا لهذا التطبيق بشركتي Activision وSony.", "Unofficial: neither it nor this app has anything to do with Activision or Sony.")
            + "\n\n• " + L.t("الخادم وكود اللعب عبره من عمل Ryu7w7 ومشروع OCTR. شكرًا لهم!", "The server and the code to play on it are the work of Ryu7w7 and the OCTR project. Thank you!")
            + "\n\n• " + L.t("عند الإبلاغ عن مشكلة اذكر دائمًا أنك تلعب على أندرويد.", "When you report a problem, always say that you play on Android.")
            + "\n\n• " + L.t("تُنزَّل الآن ملفات من صفحة OCTR على GitHub: ", "Files are now downloaded from OCTR's page on GitHub: ") + L.ltr(size)
            + "\n\n• " + L.t("بعد أول تشغيل تأخذ ملفاته نحو 400 ميغابايت من مساحة الهاتف.", "After the first start its files take about 400 MB of the phone's storage.")
            + "\n\n• " + L.t("لا يُرسَل شيء إلى الخادم الآن، ويمكنك إيقافه من هنا في أي وقت.", "Nothing is sent to the server now, and you can turn it off here at any time."))
            .setPositiveButton(L.t("موافق، نزّل الملفات", "I agree, download"), (d, w) -> {
                try { OnlineStart.turnOn(this); } catch (Exception e) { said = e.getMessage() == null ? e.toString() : e.getMessage(); refresh(); return; }
                fetch();
            }).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    private void fetch() {
        doing = L.t("تنزيل ملفات الأونلاين: ", "Downloading the online files: ");
        work(() -> {
            int[] shown = {-1};
            try {
                OnlineStart.parts(this).fetch(OnlineStart.fetched(this), DriverSources.GITHUB, (done, total) -> {
                    int n = (int) (100 * done / total);
                    if (n == shown[0]) return;
                    shown[0] = n;
                    ui.post(() -> { if (doingLine != null) doingLine.setText(doing + n + "%"); });
                }, stop);
                ui.post(() -> { if (!isDestroyed()) Toast.makeText(this, L.t("✓ مجهّز على هذا الهاتف، وينتظر فتح الخادم.", "✓ Set up on this phone, waiting for the server to open."), Toast.LENGTH_LONG).show(); });
            } finally { ui.post(() -> doing = ""); }
        });
    }
    private void turnOff() {
        if (Game.current != null && Game.current.running()) { said = L.t("اللعبة مفتوحة. أغلقها أولًا.", "The game is open. Close it first."); refresh(); return; }
        new Popup(this).setTitle(L.t("إيقاف الأونلاين وحذف ملفاته", "Turn off online play and delete its files"))
            .setMessage(L.t("تُحذف ملفات الأونلاين التي صنعها التطبيق ونزّلها فقط. لا تتأثر لعبتك ولا حفظك ولا موداتك. يمكنك تجهيزه من جديد متى شئت.",
                "Only the online files that the app made and downloaded are deleted. Your game, saves and mods are not touched. You can set it up again whenever you like."))
            .setPositiveButton(L.t("أوقف واحذف", "Turn off and delete"), (d, w) -> work(() -> OnlineStart.turnOff(this))).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    /** The rooms of the public server, with the people in them. but: the one this player is in. */
    private void others(GameInfo g, WifiSession in) {
        java.util.List<PublicRooms.Room> some = new java.util.ArrayList<>();
        if (rooms != null) for (PublicRooms.Room r : rooms) if (r.edition.equals(g.title) && r.build.equals(WifiSession.FAR_BUILD) && (in == null || !r.link.sameRoom(in.secret))) some.add(r);
        if (in == null) {
            if (rooms == null) text(roomsWhy.isEmpty() ? L.t("نبحث عن المتصلين…", "Looking for people…") : roomsWhy, 14, roomsWhy.isEmpty() ? Look.GREY : Look.WARN);
            else text(some.isEmpty() ? L.t("لا يوجد أحد الآن. ادخل وانتظر، وسيراك من يأتي بعدك.", "Nobody is here now. Enter and wait: whoever comes next will see you.")
                : L.t("المتصلون الآن: ", "Online now: ") + L.ltr("" + PublicRooms.people(rooms, g.title, WifiSession.FAR_BUILD)), 15, some.isEmpty() ? Look.GREY : Look.WHITE);
        }
        for (PublicRooms.Room r : some) {
            text((r.playing ? "🏁 " : "● ") + L.ltr(r.players.size() + "/" + LanRoom.MAX) + "  " + L.ltr(String.join(", ", r.players)) + (r.playing ? L.t(" · في اللعبة", " · in the game") : ""), 14, Look.WHITE);
            if (some.size() > 1 || in != null) button(L.t("انضم إليهم", "Join them"), v -> enter(r)).setEnabled(!working && r.players.size() < LanRoom.MAX && (in == null || !in.host() || in.room.players().size() == 1)); // a host would close its room on the others
        }
    }
    private void scanner() {
        text(L.t("وجّه الكاميرا إلى الرمز على شاشة المضيف.", "Point the camera at the code on the host's screen."), 14, Look.WHITE);
        camera = new WifiCamera(this, t -> { if (scanning) join(t); }, () -> { scanning = false; said = L.t("تعذر فتح الكاميرا.", "The camera could not be opened."); refresh(); });
        page.addView(camera, new LinearLayout.LayoutParams(-1, 0, 1));
        camera.setMinimumHeight(dp(180));
        button(L.t("رجوع", "Back"), v -> scan(false)).requestFocus();
        camera.start();
    }
    private void room(WifiSession s) {
        if (!s.over.isEmpty()) {
            panel(() -> text(WifiSession.why(s.over), 16, Look.WARN));
            if (s.open) big(L.t("ادخل الخادم العام", "Enter the public server"), v -> enter(null)).setEnabled(!working);
            big(L.t("حسنًا", "OK"), v -> leave()).requestFocus();
            return;
        }
        if (s.lostSince != 0) text(s.banner(), 14, Look.WARN);
        if (s.place.mobileFirst) text(L.t("هذا الواي فاي بلا إنترنت، والهاتف يفضّل بيانات الجوال: أوقفها قبل السباق وإلا لن ترى اللعبة بقية اللاعبين.", "This Wi-Fi has no internet and the phone prefers mobile data: turn it off before the race, or the game will not see the others."), 13, Look.WARN);
        LinearLayout outer = page, first = column(), then = column();
        LinearLayout both = new LinearLayout(this);
        both.setOrientation(wide() ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams a = wide() ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2), b = wide() ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2);
        if (wide()) b.setMarginStart(dp(14));
        both.addView(first, a);
        both.addView(then, b);
        outer.addView(both);
        Map<String, Object> room = MiniJson.object(MiniJson.parse(s.json()));
        boolean started = MiniJson.text(room, "state").equals("started");
        page = s.host() ? then : first;
        panel(() -> players(room, s));
        if (s.open) { everyone(s, first, then); page = outer; return; }
        if (s.host()) { page = first; if (!started) panel(() -> code(s)); else panel(this::steps); page = then; hostButtons(s, room, started); }
        else { page = then; if (started) panel(this::steps); guestButtons(s, room, started); }
        page = outer;
    }
    /** A public room: no code, nobody to wait for. */
    private void everyone(WifiSession s, LinearLayout first, LinearLayout then) {
        page = then;
        again(s);
        panel(() -> {
            text(L.t("داخل اللعبة", "In the game"), 17, Look.GOLD);
            text(L.t("Online ← Matchmaking، ثم اختر نوع السباق و Confirm. كل من يفعل ذلك في هذه الغرفة يلتقي في ردهة واحدة، ويبدأ السباق وحده من لاعبين فأكثر.", "Online → Matchmaking, then choose the kind of race and Confirm. All in this room who do so meet in one lobby, and the race starts by itself from two players on."), 14, Look.WHITE);
            text(L.t("إن كان الآخرون في سباق فانتظر في شاشة البحث: تنضم إليهم بعده.", "If the others are racing, stay on the search screen: you join them afterwards."), 13, Look.GREY);
        });
        if (s.host()) {
            text(L.t("هاتفك يستضيف هذه الغرفة: إن غادرتها انتهت عند الجميع.", "Your phone hosts this room: if you leave, it ends for everyone."), 13, Look.GREY);
            button(L.t("الحواسيب: ", "Computers: ") + computers(s.room.computers()), v -> chooseComputers(s));
        }
        button(L.t("مغادرة الغرفة", "Leave the room"), v -> onBackPressed());
        if (rooms == null || rooms.size() < 2) return;
        page = first;
        panel(() -> { text(L.t("غرف أخرى", "Other rooms"), 17, Look.GOLD); others(GameInfo.read(this), s); });
    }
    private void players(Map<String, Object> room, WifiSession s) {
        String me = s.name;
        rows.clear(); words.clear();
        java.util.List<Object> all = MiniJson.array(room.get("players"));
        text(L.t("اللاعبون ", "Players ") + L.ltr(all.size() + "/" + LanRoom.MAX), 17, Look.GOLD);
        for (Object x : all) {
            Map<String, Object> p = MiniJson.object(x);
            String name = MiniJson.text(p, "name");
            boolean ready = Boolean.TRUE.equals(p.get("ready")), game = Boolean.TRUE.equals(p.get("playing"));
            String line = (game ? "🏁 " : s.open ? "● " : ready ? "✔ " : "… ") + L.ltr(name) + (Boolean.TRUE.equals(p.get("host")) ? L.t(" · المضيف", " · host") : "") + (MiniJson.text(p, "kind").equals(LanRoom.PC) ? L.t(" · حاسوب", " · computer") : "")
                + (name.equals(me) ? L.t(" · أنت", " · you") : "") + (game ? L.t(" · في اللعبة", " · in the game") : s.open ? "" : ready ? L.t(" · جاهز", " · ready") : L.t(" · ليس جاهزًا بعد", " · not ready yet"));
            words.put(name, line);
            rows.put(name, text(line, 15, !s.open && (game || ready) ? Look.GOOD : Look.WHITE));
        }
    }
    private void code(WifiSession s) {
        String link;
        try { link = link(s); } catch (LanRoom.Refused e) { link = null; }
        if (link != null && link.length() > Qr.MOST) text(L.t("عنوان خدمتك أطول من أن يُعرض كرمز QR. انسخ الرمز وأرسله.", "Your service's address is too long for a QR code. Copy the code and send it."), 14, Look.WHITE);
        else if (link != null) {
            boolean[][] q = Qr.draw(link.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            int n = q.length + 8; // the white edge belongs to the code
            Bitmap m = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
            m.eraseColor(0xffffffff);
            for (int y = 0; y < q.length; ++y) for (int x = 0; x < q.length; ++x) if (q[y][x]) m.setPixel(x + 4, y + 4, 0xff000000);
            BitmapDrawable d = new BitmapDrawable(getResources(), m);
            d.setFilterBitmap(false); // sharp squares
            ImageView i = new ImageView(this);
            i.setImageDrawable(d);
            i.setScaleType(ImageView.ScaleType.FIT_CENTER);
            i.setContentDescription(L.t("رمز الانضمام إلى الغرفة", "The code to join the room"));
            int side = Math.min(dp(300), dp(Math.min(getResources().getConfiguration().screenHeightDp - 150, getResources().getConfiguration().screenWidthDp - 80)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(dp(170), side), Math.max(dp(170), side));
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            page.addView(i, lp);
        }
        left = text("", 13, Look.SKY);
        if (s.relay != null && s.service != null) text(L.t("الخدمة: ", "Service: ") + L.ltr(s.service), 13, Look.GREY);
        final String copy = link;
        button(L.t("رمز جديد", "New code"), v -> { s.room.newCode(); refresh(); });
        if (copy != null) button(L.t("نسخ الرمز", "Copy the code"), v -> {
            ClipData c = ClipData.newPlainText("CTR", copy);
            android.os.PersistableBundle secret = new android.os.PersistableBundle();
            secret.putBoolean("android.content.extra.IS_SENSITIVE", true); // not shown by the system's own clipboard notice
            c.getDescription().setExtras(secret);
            getSystemService(ClipboardManager.class).setPrimaryClip(c);
            Toast.makeText(this, L.t("نُسخ. أرسله لمن تريد في غرفتك فقط.", "Copied. Send it only to those you want in your room."), Toast.LENGTH_LONG).show();
        });
        second();
    }
    private void hostButtons(WifiSession s, Map<String, Object> room, boolean started) {
        int all = 0, ready = 0;
        for (Object x : MiniJson.array(room.get("players"))) { ++all; if (Boolean.TRUE.equals(MiniJson.object(x).get("ready"))) ++ready; }
        if (!started) {
            Button b = big(L.t("ابدأ السباق", "Start race"), v -> s.room.start(true)); // every phone in the room then opens the game, this one too (refresh)
            b.setEnabled(all > 1 && ready == all && !working);
            if (all < 2) text(L.t("بانتظار لاعب آخر.", "Waiting for another player."), 13, Look.GREY);
            else if (ready < all) text(L.t("بانتظار أن يضغط الجميع «جاهز».", "Waiting for everyone to press Ready."), 13, Look.GREY);
            else b.requestFocus();
            int pc = s.room.computers();
            button(L.t("الحواسيب: ", "Computers: ") + computers(pc), v -> chooseComputers(s));
            if (pc == LanRoom.ALWAYS) text(s.relay != null ? L.t("يدخل أي حاسوب لديه رمز الغرفة دون سؤالك.", "Any computer with the room's code joins without asking you.")
                : L.t("يدخل أي حاسوب على شبكة الواي فاي هذه دون سؤالك، حتى دون رمز الغرفة.", "Any computer on this Wi-Fi joins without asking you, even without the room's code."), 13, Look.GREY);
        } else again(s);
        button(L.t("إغلاق الغرفة", "Close the room"), v -> onBackPressed());
    }
    private void guestButtons(WifiSession s, Map<String, Object> room, boolean started) {
        boolean ready = false;
        for (Object x : MiniJson.array(room.get("players"))) { Map<String, Object> p = MiniJson.object(x); if (MiniJson.text(p, "name").equals(s.name)) ready = Boolean.TRUE.equals(p.get("ready")); }
        final boolean now = ready;
        if (started) again(s);
        else {
            Button b = big(now ? L.t("لست جاهزًا", "Not ready") : L.t("جاهز", "Ready"), v -> work(() -> s.client.ready(!now)));
            b.setEnabled(!working);
            b.requestFocus();
            text(L.t("يبدأ المضيف السباق، فتُفتح اللعبة هنا وحدها.", "The host starts the race; the game then opens here by itself."), 13, Look.GREY);
        }
        button(L.t("مغادرة الغرفة", "Leave the room"), v -> onBackPressed());
    }
    /** The race has begun: the game again, if it was left or did not open. */
    private void again(WifiSession s) {
        big(L.t("افتح اللعبة", "Open the game"), v -> { if (WifiSession.playing()) startActivity(new Intent(this, MainActivity.class)); else play(s); }).setEnabled(!working);
    }
    private void steps() {
        text(L.t("داخل اللعبة", "In the game"), 17, Look.GOLD);
        text(L.t("المضيف: Online ← Private Match ← Go to Lobby، ثم ينتظر الجميع ويبدأ من هناك.", "Host: Online → Private Match → Go to Lobby, wait for everyone, then start from there."), 14, Look.WHITE);
        text(L.t("البقية: Online، ثم قائمة الأصدقاء، ثم اسم المضيف، ثم Join.", "Everyone else: Online, then the friends list, the host's name, Join."), 14, Look.WHITE);
        text(L.t("لا تتوقف اللعبة عند تركها. بعد 3 دقائق بعيدًا عنها تُغلق وحدها.", "The game does not pause when you leave it. After 3 minutes away it is closed."), 12, Look.GREY);
    }

    // ---- building blocks ----
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private void panel(Runnable inside) {
        LinearLayout outer = page, p = column();
        p.setPadding(dp(16), dp(10), dp(16), dp(12));
        p.setBackground(Look.panel(dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        outer.addView(p, lp);
        page = p;
        try { inside.run(); } finally { page = outer; }
    }
    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(4), 0, dp(4));
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setTextDirection(L.ar() ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        page.addView(t);
        return t;
    }
    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(new android.content.res.ColorStateList(new int[][] {{-android.R.attr.state_enabled}, {}}, new int[] {0x80ffffff, Look.WHITE}));
        b.setTextSize(14);
        b.setBackground(Look.button(dp(1)));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        page.addView(b, lp);
        return b;
    }
    private Button big(String s, View.OnClickListener l) {
        Button b = button(s, l);
        b.setTextSize(20);
        b.setTextColor(new android.content.res.ColorStateList(new int[][] {{-android.R.attr.state_enabled}, {}}, new int[] {0x800b3f73, Look.INK}));
        Look.title(b);
        b.setShadowLayer(0, 0, 0, 0);
        b.setBackground(Look.slant(this, Look.ICE_TOP, Look.ICE, Look.GOLD, false));
        b.setMinimumHeight(dp(56));
        return b;
    }
}
