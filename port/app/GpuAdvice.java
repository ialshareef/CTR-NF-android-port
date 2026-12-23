package dev.ctrnf.testapp;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The first-use suggestion of the Play page: Performance (720p) on an Adreno 7xx, where the game's own 1080p keeps the
 *  GPU at its limit (measured on an Adreno 750: analysis/GRAPHICS_QUALITY_SUSTAINED_STUDY.md). It is only a suggestion:
 *  nothing changes without a tap, and a player who ever chose graphics settings, or answered it, never sees it. Other
 *  GPUs get none, because nothing was measured there. */
final class GpuAdvice {
    private GpuAdvice() { }
    /** In app.properties once the player kept the game's own setting. */
    static final String ANSWERED = "graphics_advice";
    private static final Pattern ADRENO = Pattern.compile("Adreno\\s*(?:\\(TM\\))?\\s*(\\d{3})(?!\\d)", Pattern.CASE_INSENSITIVE);

    /** The Adreno's number in an OpenGL renderer name ("Adreno (TM) 750"), or 0. */
    static int adreno(String renderer) {
        Matcher m = ADRENO.matcher(renderer == null ? "" : renderer);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** Whether to suggest 720p: an Adreno 7xx, no graphics settings stored yet, not answered, and 720p can be used now. */
    static boolean suggest(String renderer, boolean chosen, String answered, String problem720) {
        return adreno(renderer) / 100 == 7 && !chosen && answered == null && problem720 == null;
    }

    private static volatile String renderer; // null: not asked yet
    private static boolean asked;

    /** The phone's OpenGL renderer name; null while it is not known yet, and then ready runs (on a thread) once it is. */
    static synchronized String renderer(Runnable ready) {
        if (renderer == null && !asked) {
            asked = true;
            new Thread(() -> { renderer = ask(); ready.run(); }, "gpu name").start();
        }
        return renderer;
    }

    /** Asks the phone's own OpenGL driver, with a 1x1 surface that is never shown; "" when it does not answer. */
    private static String ask() {
        EGLDisplay d = EGL14.EGL_NO_DISPLAY;
        EGLContext c = EGL14.EGL_NO_CONTEXT;
        EGLSurface s = EGL14.EGL_NO_SURFACE;
        try {
            d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] v = new int[2], n = new int[1];
            if (!EGL14.eglInitialize(d, v, 0, v, 1)) return "";
            EGLConfig[] configs = new EGLConfig[1];
            int[] want = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE};
            if (!EGL14.eglChooseConfig(d, want, 0, configs, 0, 1, n, 0) || n[0] == 0) return "";
            c = EGL14.eglCreateContext(d, configs[0], EGL14.EGL_NO_CONTEXT, new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            s = EGL14.eglCreatePbufferSurface(d, configs[0], new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
            if (!EGL14.eglMakeCurrent(d, s, s, c)) return "";
            String name = GLES20.glGetString(GLES20.GL_RENDERER);
            return name == null ? "" : name;
        } catch (RuntimeException e) {
            return "";
        } finally { // never eglTerminate: the display is shared with the app's own windows
            if (d != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (s != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(d, s);
                if (c != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(d, c);
                EGL14.eglReleaseThread();
            }
        }
    }
}
