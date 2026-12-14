package dev.ctrnf.testapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.io.File;
import java.util.List;
import java.util.Properties;

/** The app's start screen: play, then the settings in sections (Graphics, Display, GPU Driver, Touch Controls, Mods,
 *  Performance, Restore Defaults). Every choice is stored under settings/ (beside the saves, never in them) and is
 *  used at the next start of the game screen. Tests by adb still start MainActivity directly with their own words. */
public final class Launcher extends Activity {
    private static final int PICK_DRIVER = 1;
    private LinearLayout page;
    private final int white = Color.WHITE, grey = Color.rgb(170, 178, 190), warn = Color.rgb(255, 190, 90), good = Color.rgb(140, 220, 150);
    private String driverMessage;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(48, 32, 48, 64);
        scroll.addView(page);
        scroll.setBackgroundColor(Color.rgb(16, 20, 28));
        setContentView(scroll);
    }

    @Override protected void onResume() { super.onResume(); build(); }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, 12, 0, 12);
        page.addView(t);
        return t;
    }
    private void section(String title) {
        TextView t = text(title, 21, white);
        t.setPadding(0, 40, 0, 8);
    }
    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        page.addView(b);
        return b;
    }
    private RadioButton radio(RadioGroup g, int id, String label, boolean on) {
        RadioButton r = new RadioButton(this);
        r.setId(id);
        r.setText(label);
        r.setTextColor(white);
        g.addView(r);
        if (on) r.setChecked(true);
        return r;
    }
    private void act(Runnable r) {
        try { r.run(); } catch (RuntimeException e) { text("خطأ: " + e.getMessage(), 14, Color.rgb(255, 120, 120)); }
    }
    private interface Job { void run() throws Exception; }
    private Runnable io(Job j) { return () -> { try { j.run(); } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); } }; }

    /** Performance settings: frame pacing in the presenter, the performance panel (BB_PERF). */
    static File appState(android.content.Context c) { return new File(Mods.settingsDir(c), "app.properties"); }

    private void build() {
        page.removeAllViews();
        text("CTR Nitro-Fueled — تجريبي", 24, white);
        Properties app = Mods.load(appState(this));
        Button play = button("ابدأ اللعب", v -> {
            StringBuilder mode = new StringBuilder("game");
            if (app.getProperty("pacing", "1").equals("0")) mode.append(" BB_PRESENT_PACING=0");
            if (app.getProperty("perf", "0").equals("1")) mode.append(" BB_PERF=1");
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("mode", mode.toString());
            startActivity(i);
        });
        play.setTextSize(20);
        graphics();
        display();
        driver();
        controls();
        mods();
        performance(app);
        defaults();
    }

    // ---- Graphics: the render resolution and motion blur (game patches, Mods.java) ----
    private void graphics() {
        section("الرسوم (Graphics) — دقة التصيير داخل اللعبة");
        Properties g = Mods.load(Mods.graphicsState(this));
        String preset = g.getProperty("preset", "balanced");
        String[] labels = {"الأداء — تصيير 720p، دون ضبابية الحركة (أبرد: سخونة أقل بنحو 70%)",
                           "موفّر — تصيير 900p مكبَّرًا بـ FSR 1 إلى 1080p (سخونة أقل بنحو 35%، و1.9 واط أقل)",
                           "متوازن — 1080p، إعداد اللعبة الأصلي (الافتراضي)",
                           "جودة — 1440p (مسار PS4 Pro)", "فائق — 2160p (تجريبي، ثقيل جدًا)", "مخصص"};
        RadioGroup presets = new RadioGroup(this);
        for (int i = 0; i < Mods.PRESETS.length; ++i) {
            RadioButton r = radio(presets, 100 + i, labels[i], Mods.PRESETS[i].equals(preset));
            String res = i == 0 ? "720" : i == 1 ? "900" : i == 3 ? "1440" : i == 4 ? "2160" : null;
            String why = res == null ? null : Mods.resolutionProblem(this, res);
            if (why != null) { r.setEnabled(false); r.setText(labels[i] + "\n  غير متاح: " + why); }
        }
        presets.setOnCheckedChangeListener((grp, id) -> act(() -> { g.setProperty("preset", Mods.PRESETS[id - 100]); saveGraphics(g); }));
        page.addView(presets);
        if (preset.equals("custom")) {
            text("دقة التصيير الداخلية", 15, white);
            RadioGroup res = new RadioGroup(this);
            res.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < Mods.RESOLUTIONS.length; ++i)
                radio(res, 200 + i, Mods.RESOLUTIONS[i] + "p", Mods.RESOLUTIONS[i].equals(Mods.resolution(g)))
                    .setEnabled(Mods.resolutionProblem(this, Mods.RESOLUTIONS[i]) == null);
            res.setOnCheckedChangeListener((grp, id) -> act(() -> { g.setProperty("render_res", Mods.RESOLUTIONS[id - 200]); saveGraphics(g); }));
            page.addView(res);
            CheckBox blur = new CheckBox(this);
            blur.setText("ضبابية الحركة (Motion blur)");
            blur.setTextColor(white);
            blur.setChecked(Mods.motionBlur(g));
            blur.setOnCheckedChangeListener((v, on) -> act(() -> { g.setProperty("motion_blur", on ? "1" : "0"); saveGraphics(g); }));
            page.addView(blur);
        }
        text("الحالي: تصيير " + Mods.resolution(g) + "p، ضبابية الحركة " + (Mods.motionBlur(g) ? "تعمل" : "متوقفة")
             + ".\nالإخراج: 1920×1080 حتى 1080p، و3840×2160 فوقها. طريقة وضعه على الشاشة في قسم العرض.\n"
             + "غير متاح في هذه النسخة: جودة الخامات، الظلال، تنعيم الحواف، الترشيح، وجودة المؤثرات (الأسباب في التقرير).", 13, grey);
        button("استعادة إعدادات الرسوم الافتراضية", v -> act(() -> saveGraphics(new Properties())));
    }
    private void saveGraphics(Properties g) { io(() -> Mods.store(Mods.graphicsState(this), g)).run(); build(); }

    // ---- Display: where the picture goes on the screen (Display.java, the presenter's geometry) ----
    private void display() {
        section("العرض (Display) — طريقة وضع الصورة على الشاشة");
        text("لا يغيّر دقة التصيير ولا يكلّف شيئًا من الأداء: يغيّر مكان الصورة وحجمها فقط. يُطبَّق عند فتح شاشة اللعب التالية.", 13, grey);
        Properties d = Mods.load(Display.state(this));
        Display.Preview preview = new Display.Preview(this);
        String[] labels = {
            "Fit / Maintain Aspect Ratio (الافتراضي) — الصورة كاملة بنسبتها الأصلية 16:9، وأشرطة سوداء على الجانبين",
            "Stretch — تملأ الشاشة كلها، وتتغير نسبة الصورة (تمدد أفقي)",
            "Crop to Fill (Fill Screen) — تملأ الشاشة بنسبتها الأصلية، ويُقص الزائد من الأعلى والأسفل",
            "Integer Scaling — مضاعف صحيح لبكسلات الصورة (على هذه الشاشة 1×)، دون أي تحجيم كسري",
            "Custom Aspect Ratio — الصورة كاملة بالنسبة التي تختارها"};
        RadioGroup modes = new RadioGroup(this);
        String mode = Display.mode(d);
        for (int i = 0; i < Display.MODES.length; ++i) radio(modes, 300 + i, labels[i], Display.MODES[i].equals(mode));
        modes.setOnCheckedChangeListener((g, id) -> act(() -> { d.setProperty("mode", Display.MODES[id - 300]); saveDisplay(d); }));
        page.addView(modes);
        if (mode.equals("aspect")) {
            int[] a = Display.aspect(d);
            RadioGroup aspects = new RadioGroup(this);
            aspects.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < Display.ASPECTS.length; ++i) radio(aspects, 400 + i, Display.ASPECTS[i], Display.ASPECTS[i].equals(a[0] + ":" + a[1]));
            aspects.setOnCheckedChangeListener((g, id) -> act(() -> { d.setProperty("aspect", Display.ASPECTS[id - 400]); saveDisplay(d); }));
            page.addView(aspects);
            LinearLayout row = new LinearLayout(this);
            EditText custom = new EditText(this);
            custom.setText(a[0] + ":" + a[1]);
            custom.setTextColor(white);
            custom.setMinEms(5);
            row.addView(custom);
            Button set = new Button(this);
            set.setText("نسبة مخصصة W:H");
            set.setAllCaps(false);
            set.setOnClickListener(v -> act(() -> {
                Properties t = new Properties();
                t.setProperty("aspect", custom.getText().toString().trim());
                int[] n = Display.aspect(t);
                if (!(n[0] + ":" + n[1]).equals(custom.getText().toString().trim())) throw new RuntimeException("اكتب نسبة مثل 19:9 (من 1 إلى 100)");
                d.setProperty("aspect", n[0] + ":" + n[1]);
                saveDisplay(d);
            }));
            row.addView(set);
            page.addView(row);
            text("نسبة غير 16:9 تغيّر شكل الصورة (تمدد أو انضغاط)، لأن اللعبة ترسم 16:9 دائمًا.", 12, warn);
        }
        TextView zl = text("حجم الصورة (Zoom): " + Display.zoom(d) + "% — يصغّر الصورة لتبتعد عن حواف الشاشة المستديرة", 14, white);
        SeekBar zoom = new SeekBar(this);
        zoom.setMin(50);
        zoom.setMax(100);
        zoom.setProgress(Display.zoom(d));
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                d.setProperty("zoom", String.valueOf(v));
                zl.setText("حجم الصورة (Zoom): " + v + "%");
                preview.show(d);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { io(() -> Mods.store(Display.state(Launcher.this), d)).run(); }
        });
        page.addView(zoom);
        text("معاينة على شكل شاشة هذا الهاتف (الدائرة تكشف أي تمدد، والإطار الأبيض حواف الصورة):", 13, grey);
        preview.show(d);
        page.addView(preview);
        text("ملء الشاشة (Fullscreen) يعمل دائمًا: أشرطة النظام مخفية ومنطقة الكاميرا مستخدمة. الدقة المخصصة (Custom Resolution) هي دقة التصيير في قسم الرسوم.", 12, grey);
        button("استعادة العرض الافتراضي", v -> act(() -> saveDisplay(new Properties())));
    }
    private void saveDisplay(Properties d) { io(() -> Mods.store(Display.state(this), d)).run(); build(); }

    // ---- GPU Driver: the bundled Turnip or an added one (Drivers.java) ----
    private void driver() {
        section("تعريف الرسوم (GPU Driver)");
        text("الجهاز: " + Drivers.device(), 13, grey);
        String problem = Drivers.deviceProblem();
        if (problem != null) text(problem, 13, warn);
        String active = Drivers.active(this);
        RadioGroup g = new RadioGroup(this);
        radio(g, 500, "Turnip المدمج (Mesa " + Drivers.bundledVersion(this) + ") — الافتراضي، مختبر", active.equals(Drivers.BUNDLED));
        List<Drivers.Driver> ds = Drivers.list(this);
        for (int i = 0; i < ds.size(); ++i) {
            Drivers.Driver x = ds.get(i);
            String st = x.status.equals("ok") ? "يعمل" + (x.gpu.isEmpty() ? "" : " (" + x.gpu + ")") : x.status.equals("failed") ? "فشل: " + x.error : "لم يُجرَّب بعد";
            RadioButton r = radio(g, 501 + i, x.name + " — " + x.version + "\n  " + st + "\n  من: " + x.source, x.id.equals(active));
            if (x.status.equals("failed")) r.setTextColor(warn);
        }
        g.setOnCheckedChangeListener((grp, id) -> act(() -> {
            io(() -> Drivers.setActive(this, id == 500 ? Drivers.BUNDLED : ds.get(id - 501).id)).run();
            build();
        }));
        page.addView(g);
        if (driverMessage != null) text(driverMessage, 13, driverMessage.contains("not") ? warn : good);
        Button pick = button("إضافة تعريف من ملف (.zip أو .so)…", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, PICK_DRIVER);
        });
        pick.setEnabled(problem == null);
        button("استيراد كل ما في مجلد التعريفات", v -> new Thread(() -> {
            List<String> r = Drivers.importFolder(this);
            runOnUiThread(() -> { driverMessage = String.join("\n", r); build(); });
        }).start()).setEnabled(problem == null);
        text("المجلد: " + Drivers.dropFolder(this), 12, grey);
        if (!ds.isEmpty()) {
            Drivers.Driver chosen = active.equals(Drivers.BUNDLED) ? null : Drivers.get(this, active);
            if (chosen != null) button("حذف التعريف المختار: " + chosen.name, v -> act(io(() -> { Drivers.remove(this, chosen.id); build(); })));
        }
        text("يُقبل التعريف إذا كان مكتبة ARM64 تصدّر مدخل تعريف Vulkan (ICD أو حزمة adrenotools). لا يُستبدل أي ملف في النظام ولا يلزم Root. "
             + "إذا لم تظهر صورة خلال 60 ثانية أو انتهت اللعبة قبل أول صورة، يُعلَّم التعريف «فشل» ويعود التطبيق تلقائيًا إلى المدمج. "
             + "تعريف Qualcomm الأصلي غير معروض: يفقد الجهاز (device lost) في هذه اللعبة.", 12, grey);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_DRIVER || result != RESULT_OK || data == null || data.getData() == null) return;
        driverMessage = "جارٍ الفحص…";
        build();
        new Thread(() -> {
            String m;
            try { Drivers.Driver d = Drivers.add(this, data.getData()); m = "added \"" + d.name + "\" " + d.version + " (" + d.entry + ")"; }
            catch (Exception e) { m = "not added: " + e.getMessage(); }
            final String msg = m;
            runOnUiThread(() -> { driverMessage = msg; build(); });
        }).start();
    }

    // ---- Touch Controls: the layouts (Controls.java) and their editor ----
    private void controls() {
        section("أزرار اللمس (Touch Controls)");
        String active = Controls.active(this);
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < Controls.LAYOUTS.length; ++i)
            radio(g, 600 + i, Controls.LAYOUT_NAMES[i] + (Controls.changed(this, Controls.LAYOUTS[i]) ? " (معدّل)" : ""), Controls.LAYOUTS[i].equals(active));
        g.setOnCheckedChangeListener((grp, id) -> act(io(() -> { Controls.setActive(this, Controls.LAYOUTS[id - 600]); build(); })));
        page.addView(g);
        button("Edit Touch Controls", v -> startActivity(new Intent(this, ControlsEditor.class)));
        button("استعادة التخطيط المختار إلى شكله الأصلي", v -> act(() -> { Controls.reset(this, active); build(); }));
        text("في المحرر: المس زرًا لاختياره واسحبه، وغيّر حجمه وشفافيته وإظهاره، و«Spacing» يباعد أزرار المجموعة (أزرار الوجه، الأسهم). "
             + "الأزرار المتداخلة تظهر بالأحمر ولا يُحفظ التخطيط حتى تُفصل. زر ☰ يفتح قائمة الإيقاف (ومنها المحرر وExit Game) ولا يُخفى.", 12, grey);
    }

    // ---- Mods (Mods.java) ----
    private void mods() {
        section("المودات (Mods)");
        List<Mods.Mod> mods = Mods.list(this);
        if (mods.isEmpty()) text("لا توجد مودات في " + Mods.root(this) + "/mods", 14, grey);
        for (Mods.Mod m : mods) {
            Switch s = new Switch(this);
            s.setText(m.name + (m.version.isEmpty() ? "" : "  v" + m.version));
            s.setTextColor(white);
            s.setTextSize(17);
            s.setChecked(m.enabled && m.problem == null);
            s.setEnabled(m.problem == null);
            s.setOnCheckedChangeListener((v, on) -> act(io(() -> { Mods.setEnabled(this, m.id, on); build(); })));
            page.addView(s);
            StringBuilder d = new StringBuilder(m.description);
            if (!m.author.isEmpty()) d.append("\nالمؤلف: ").append(m.author);
            if (m.save.equals("separate")) d.append("\nيستعمل ملف حفظ منفصلًا (saves/mods-…)، ولا يمس حفظك الأصلي. أول مرة تظهر اتفاقية الترخيص فيه.");
            d.append("\nالحالة: ").append(m.problem != null ? "غير صالح — " + m.problem : m.enabled ? "مفعّل" : "متوقف");
            text(d.toString(), 13, m.problem != null ? warn : grey);
        }
        button("إيقاف كل المودات", v -> act(io(() -> { Mods.disableAll(this); build(); })));
    }

    // ---- Performance ----
    private void performance(Properties app) {
        section("الأداء (Performance)");
        Switch pacing = new Switch(this);
        pacing.setText("انتظام الإطارات (Frame Pacing)");
        pacing.setTextColor(white);
        pacing.setChecked(!app.getProperty("pacing", "1").equals("0"));
        pacing.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("pacing", on ? "1" : "0"); Mods.store(appState(this), app); build(); })));
        page.addView(pacing);
        text("يعمل: كل إطار 33.3 ms على الشاشة (95.9% مقابل 90% دونه، وتقطع أقل بنحو 3 أضعاف)، مقابل نحو 15 ms تأخير عرض. متوقف: أقل تأخير، وتقطع أكثر.", 12, grey);
        Switch perf = new Switch(this);
        perf.setText("لوحة الأداء (FPS، المعالج، الرسوم، الحرارة)");
        perf.setTextColor(white);
        perf.setChecked(app.getProperty("perf", "0").equals("1"));
        perf.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("perf", on ? "1" : "0"); Mods.store(appState(this), app); build(); })));
        page.addView(perf);
        text("تكتب أيضًا جلسة قياس في " + new File(Mods.root(this), "perf") + ".", 12, grey);
    }

    // ---- Restore Defaults ----
    private void defaults() {
        section("استعادة الافتراضي (Restore Defaults)");
        text("يعيد الرسوم والعرض وأزرار اللمس (كل التخطيطات) والتعريف المدمج والأداء، ويوقف المودات. لا يحذف ملفات الحفظ ولا التعريفات المضافة ولا المودات.", 12, grey);
        button("استعادة كل الإعدادات الافتراضية", v -> new AlertDialog.Builder(this).setTitle("Restore Defaults")
            .setMessage("إعادة كل الإعدادات إلى الافتراضي؟").setNegativeButton("لا", null)
            .setPositiveButton("نعم", (dlg, w) -> act(io(() -> {
                Mods.store(Mods.graphicsState(this), new Properties());
                Mods.store(Display.state(this), new Properties());
                Mods.store(appState(this), new Properties());
                Mods.disableAll(this);
                for (String id : Controls.LAYOUTS) Controls.reset(this, id);
                Controls.setActive(this, "default");
                Drivers.setActive(this, Drivers.BUNDLED);
                driverMessage = null;
                build();
            }))).show());
    }
}
