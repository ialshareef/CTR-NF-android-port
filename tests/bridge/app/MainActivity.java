package dev.ctrnf.bridgetest;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/** T8: the game's process model. The program lives in nativeLibraryDir, runs as a child process, and its
 *  output comes back line by line (screen and result.txt in the app's external
 *  files, which adb can read; some phones, REDMAGIC among them, switch logcat off). */
public final class MainActivity extends Activity {
    private TextView text;
    private ScrollView scroll;
    private PrintWriter result;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        text = new TextView(this);
        text.setTextSize(11);
        text.setTypeface(android.graphics.Typeface.MONOSPACE);
        scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(text);
        setContentView(scroll);
        if (state == null) new Thread(this::runAll, "bridge-tests").start();
    }

    private void line(String s) {
        if (result != null) { result.println(s); result.flush(); }
        runOnUiThread(() -> { text.append(s + "\n"); scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN)); });
    }

    private void runAll() {
        int failed = 0;
        try {
            result = new PrintWriter(new File(getExternalFilesDir(null), "result.txt"), "UTF-8");
            File libs = new File(getApplicationInfo().nativeLibraryDir), program = new File(libs, "libbridge_test.so");
            File reference = new File(getFilesDir(), "t6-reference.bin");
            try (InputStream in = getAssets().open("t6-reference.bin")) {
                Files.copy(in, reference.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            line("#### FEXCore defaults");
            if (run(program, libs, reference) != 0) ++failed;
            line("#### FEX_VECTORTSOENABLED=1 FEX_STRICTINPROCESSSPLITLOCKS=1");
            if (run(program, libs, reference, "FEX_VECTORTSOENABLED", "1", "FEX_STRICTINPROCESSSPLITLOCKS", "1") != 0) ++failed;
            line("#### program copied to the app's data directory");
            File copy = new File(getFilesDir(), "bridge-test");
            Files.copy(program.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
            copy.setExecutable(true);
            try {
                line("INFO  it starts there too, exit code " + run(copy, libs, reference, "--only", "T0"));
            } catch (IOException e) {
                line("INFO  not allowed: " + e.getMessage());
            }
        } catch (Throwable e) {
            line("FAIL  " + e);
            ++failed;
        }
        line("#### T8 " + (failed == 0 ? "PASSED" : "FAILED"));
    }

    /** Runs the suite; `extra`: pairs, of environment variables or (--only) of arguments. Returns the exit code. */
    private int run(File program, File libs, File reference, String... extra) throws IOException, InterruptedException {
        ProcessBuilder b = new ProcessBuilder(program.getPath(), "--golden", reference.getPath()).redirectErrorStream(true);
        b.directory(getFilesDir());
        Map<String, String> env = b.environment();
        env.clear();
        String home = getFilesDir().getPath() + "/";
        env.put("PATH", "/system/bin");
        env.put("HOME", home);
        env.put("TMPDIR", getCacheDir().getPath());
        env.put("LD_LIBRARY_PATH", libs.getPath());
        env.put("FEX_APP_CONFIG_LOCATION", home);
        env.put("FEX_APP_DATA_LOCATION", home);
        env.put("FEX_APP_CACHE_LOCATION", home);
        for (int i = 0; i + 1 < extra.length; i += 2) {
            if (extra[i].startsWith("--")) { b.command().add(extra[i]); b.command().add(extra[i + 1]); }
            else env.put(extra[i], extra[i + 1]);
        }
        long start = System.nanoTime(), first = 0;
        Process p = b.start();
        p.getOutputStream().close();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            for (String s; (s = r.readLine()) != null; ) {
                if (first == 0) first = System.nanoTime();
                line(s);
            }
        }
        int code = p.waitFor();
        line("INFO  exit code " + code + "; first line after " + (first - start) / 1000000 + " ms, end after " + (System.nanoTime() - start) / 1000000 + " ms");
        return code;
    }
}
