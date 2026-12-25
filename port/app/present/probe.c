/* CTR Android port: measurements in the presenter, for the app's measurement panel. Two parts, each off until asked for:
 *
 *  1 times     for each frame: when it came from the game, when SurfaceFlinger took it and when it was on the screen (the
 *              present fence's own signal time, from the kernel). One entry a frame, nothing waits.
 *  2 pictures  small copies (PIC_W x PIC_H) of the frames themselves, for the flash detector (FlashDetector.java). A thread
 *              of its own draws the game's buffer into a small texture with an OpenGL ES context of low priority and reads
 *              that back. The game's buffers are never held back for it: a buffer goes back to the game when it
 *              always did, and a copy that was not finished by then is thrown away and counted as missed.
 */
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES2/gl2.h>
#include <GLES2/gl2ext.h>
#include <android/log.h>
#include <android/sync.h>
#include <jni.h>
#include <poll.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdlib.h>
#include <string.h>
#include <sys/resource.h>
#include <time.h>
#include <unistd.h>

#include "bb_present_proto.h"
#include "probe.h"

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "bbprobe", __VA_ARGS__)
enum { TIMES = 1, PICTURES = 2, PIC_W = 96, PIC_H = 54, PIC_BYTES = PIC_W * PIC_H * 4, SHOWN = 128, READY = 4 };

static atomic_int what;
static int64_t now_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000000000 + ts.tv_nsec;
}

/* ---- 1: times ---- */
static struct {
    pthread_mutex_t lock;
    struct { uint64_t frame; int64_t arrived, latched; int fence; } e[SHOWN];
    unsigned head, len;
} T = {.lock = PTHREAD_MUTEX_INITIALIZER};

int probe_times_on(void) { return atomic_load(&what) & TIMES; }
void probe_shown(uint64_t frame, int64_t arrived, int64_t latched, int present_fence) {
    pthread_mutex_lock(&T.lock);
    if (T.len == SHOWN) { /* nobody reads: the oldest goes */
        if (T.e[T.head].fence >= 0) close(T.e[T.head].fence);
        T.head = (T.head + 1) % SHOWN;
        T.len--;
    }
    const unsigned at = (T.head + T.len++) % SHOWN;
    T.e[at].frame = frame; T.e[at].arrived = arrived; T.e[at].latched = latched; T.e[at].fence = present_fence;
    pthread_mutex_unlock(&T.lock);
}
/* The signal time of a fence, 0: not signalled yet, -1: none to be had. */
static int64_t signalled(int fd) {
    if (fd < 0) return -1;
    struct pollfd p = {fd, POLLIN, 0};
    if (poll(&p, 1, 0) <= 0) return 0;
    struct sync_file_info* info = sync_file_info(fd);
    if (!info) return -1;
    int64_t t = -1;
    const struct sync_fence_info* f = sync_get_fence_info(info);
    if (info->status == 1) for (uint32_t i = 0; i < info->num_fences; i++) if ((int64_t)f[i].timestamp_ns > t) t = (int64_t)f[i].timestamp_ns;
    sync_file_info_free(info);
    return t;
}
/* Fills out with {frame, arrived, latched, on the screen (0: not known)} and returns how many. */
JNIEXPORT jint JNICALL Java_dev_ctrnf_testapp_PresentProbe_times(JNIEnv* env, jclass cls, jlongArray out) {
    (void)cls;
    const int room = (*env)->GetArrayLength(env, out) / 4;
    int n = 0;
    pthread_mutex_lock(&T.lock);
    while (T.len && n < room) {
        const unsigned at = T.head;
        int64_t t = signalled(T.e[at].fence);
        if (t == 0 && now_ns() - T.e[at].arrived < 1000000000) break; /* still on its way: next time */
        const jlong v[4] = {(jlong)T.e[at].frame, T.e[at].arrived, T.e[at].latched, t > 0 ? t : 0};
        (*env)->SetLongArrayRegion(env, out, n++ * 4, 4, v);
        if (T.e[at].fence >= 0) close(T.e[at].fence);
        T.head = (T.head + 1) % SHOWN;
        T.len--;
    }
    pthread_mutex_unlock(&T.lock);
    return n;
}

/* ---- 2: pictures ---- */
static struct {
    pthread_mutex_t lock;
    pthread_cond_t work, done;
    int running;
    uint32_t epoch; /* +1 for each new set of buffers and each new start */
    struct { int full; AHardwareBuffer* b; uint32_t index, epoch, uses; uint64_t frame; int64_t arrived; int fence; } next;
    struct { uint64_t frame; int64_t arrived, cost; uint8_t px[PIC_BYTES]; } r[READY];
    unsigned head, len;
    uint64_t missed, copied;
} C = {.lock = PTHREAD_MUTEX_INITIALIZER, .work = PTHREAD_COND_INITIALIZER, .done = PTHREAD_COND_INITIALIZER};
static atomic_uint uses[BB_PRESENT_MAX_BUFFERS]; /* +1 each time a buffer goes back to the game */

static void drop_next(void) {
    if (!C.next.full) return;
    AHardwareBuffer_release(C.next.b);
    if (C.next.fence >= 0) close(C.next.fence);
    C.next.full = 0;
}
void probe_released(uint32_t index) { if (index < BB_PRESENT_MAX_BUFFERS) atomic_fetch_add(&uses[index], 1); }
void probe_dropped(void) {
    pthread_mutex_lock(&C.lock);
    C.epoch++;
    drop_next();
    pthread_mutex_unlock(&C.lock);
}
void probe_frame(uint32_t index, AHardwareBuffer* buffer, uint64_t frame, int64_t arrived, int fence) {
    if (!(atomic_load(&what) & PICTURES) || index >= BB_PRESENT_MAX_BUFFERS) return;
    pthread_mutex_lock(&C.lock);
    if (C.next.full) { C.missed++; drop_next(); } /* the thread is behind: the newest picture counts */
    AHardwareBuffer_acquire(buffer);
    C.next.full = 1; C.next.b = buffer; C.next.index = index; C.next.epoch = C.epoch; C.next.uses = atomic_load(&uses[index]);
    C.next.frame = frame; C.next.arrived = arrived; C.next.fence = fence >= 0 ? dup(fence) : -1;
    pthread_cond_signal(&C.work);
    pthread_mutex_unlock(&C.lock);
}

static struct {
    EGLDisplay d; EGLContext c; EGLSurface s;
    PFNEGLGETNATIVECLIENTBUFFERANDROIDPROC client;
    PFNEGLCREATEIMAGEKHRPROC create;
    PFNEGLDESTROYIMAGEKHRPROC destroy;
    PFNGLEGLIMAGETARGETTEXTURE2DOESPROC target;
    GLuint tex[BB_PRESENT_MAX_BUFFERS], small, fbo, prog;
    EGLImageKHR image[BB_PRESENT_MAX_BUFFERS];
    uint32_t epoch;
} G;

static void forget_images(void) {
    for (int i = 0; i < (int)BB_PRESENT_MAX_BUFFERS; i++) {
        if (G.image[i]) G.destroy(G.d, G.image[i]);
        if (G.tex[i]) glDeleteTextures(1, &G.tex[i]);
        G.image[i] = NULL; G.tex[i] = 0;
    }
}
static GLuint shader(GLenum type, const char* text) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &text, NULL);
    glCompileShader(s);
    return s;
}
static const char* gl_start(void) {
    memset(&G, 0, sizeof G);
    G.d = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (!eglInitialize(G.d, NULL, NULL)) return "eglInitialize";
    const EGLint want[] = {EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RED_SIZE, 8, EGL_NONE};
    EGLConfig config;
    EGLint n = 0;
    if (!eglChooseConfig(G.d, want, &config, 1, &n) || n < 1) return "eglChooseConfig";
    const char* ext = eglQueryString(G.d, EGL_EXTENSIONS);
    const int priority = ext && strstr(ext, "EGL_IMG_context_priority") != NULL;
    const EGLint attr[] = {EGL_CONTEXT_CLIENT_VERSION, 2, priority ? EGL_CONTEXT_PRIORITY_LEVEL_IMG : EGL_NONE, EGL_CONTEXT_PRIORITY_LOW_IMG, EGL_NONE};
    G.c = eglCreateContext(G.d, config, EGL_NO_CONTEXT, attr);
    if (G.c == EGL_NO_CONTEXT) return "eglCreateContext";
    const EGLint size[] = {EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE};
    G.s = eglCreatePbufferSurface(G.d, config, size);
    if (!eglMakeCurrent(G.d, G.s, G.s, G.c)) return "eglMakeCurrent";
    G.client = (PFNEGLGETNATIVECLIENTBUFFERANDROIDPROC)eglGetProcAddress("eglGetNativeClientBufferANDROID");
    G.create = (PFNEGLCREATEIMAGEKHRPROC)eglGetProcAddress("eglCreateImageKHR");
    G.destroy = (PFNEGLDESTROYIMAGEKHRPROC)eglGetProcAddress("eglDestroyImageKHR");
    G.target = (PFNGLEGLIMAGETARGETTEXTURE2DOESPROC)eglGetProcAddress("glEGLImageTargetTexture2DOES");
    if (!G.client || !G.create || !G.destroy || !G.target) return "no EGL image functions";
    glGenTextures(1, &G.small);
    glBindTexture(GL_TEXTURE_2D, G.small);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, PIC_W, PIC_H, 0, GL_RGBA, GL_UNSIGNED_BYTE, NULL);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glGenFramebuffers(1, &G.fbo);
    glBindFramebuffer(GL_FRAMEBUFFER, G.fbo);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, G.small, 0);
    if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) return "framebuffer";
    G.prog = glCreateProgram();
    glAttachShader(G.prog, shader(GL_VERTEX_SHADER, "attribute vec2 p; varying vec2 t; void main() { t = p * .5 + .5; gl_Position = vec4(p, 0., 1.); }"));
    /* Four smooth samples a point: every part of the buffer near them counts, single pixels do not flicker. */
    glAttachShader(G.prog, shader(GL_FRAGMENT_SHADER,
        "#extension GL_OES_EGL_image_external : require\nprecision highp float; varying vec2 t; uniform samplerExternalOES s;"
        "void main() { vec2 q = vec2(.25 / 96., .25 / 54.);"
        "gl_FragColor = vec4((texture2D(s, t - q).rgb + texture2D(s, t + q).rgb + texture2D(s, t + vec2(q.x, -q.y)).rgb + texture2D(s, t + vec2(-q.x, q.y)).rgb) * .25, 1.); }"));
    glBindAttribLocation(G.prog, 0, "p");
    glLinkProgram(G.prog);
    GLint ok = 0;
    glGetProgramiv(G.prog, GL_LINK_STATUS, &ok);
    if (!ok) return "shader";
    glUseProgram(G.prog);
    static const GLfloat all[] = {-1, -1, 3, -1, -1, 3};
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 0, all);
    glEnableVertexAttribArray(0);
    glViewport(0, 0, PIC_W, PIC_H);
    LOG("pictures: %s, context priority %s", (const char*)glGetString(GL_RENDERER), priority ? "low" : "usual");
    return NULL;
}
static void gl_end(void) {
    if (G.d == EGL_NO_DISPLAY) return;
    if (G.destroy) forget_images();
    eglMakeCurrent(G.d, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (G.s) eglDestroySurface(G.d, G.s);
    if (G.c) eglDestroyContext(G.d, G.c);
}

static void* copier(void* unused) {
    (void)unused;
    pthread_setname_np(pthread_self(), "bbprobe");
    setpriority(PRIO_PROCESS, (id_t)gettid(), 5);
    const char* failed = gl_start();
    if (failed) { LOG("pictures: off, %s failed", failed); atomic_fetch_and(&what, ~PICTURES); }
    uint8_t* px = malloc(PIC_BYTES);
    pthread_mutex_lock(&C.lock);
    for (;;) {
        while (C.running && (atomic_load(&what) & PICTURES) && !C.next.full) pthread_cond_wait(&C.work, &C.lock);
        if (!(atomic_load(&what) & PICTURES)) break;
        __typeof__(C.next) job = C.next;
        C.next.full = 0;
        pthread_mutex_unlock(&C.lock);
        int ok = px != NULL;
        if (job.fence >= 0) { /* the game's GPU work on this frame */
            struct pollfd p = {job.fence, POLLIN, 0};
            ok = poll(&p, 1, 200) > 0 && ok;
            close(job.fence);
        }
        const int64_t begun = now_ns();
        if (job.epoch != G.epoch) { forget_images(); G.epoch = job.epoch; }
        const uint32_t i = job.index;
        if (ok && !G.image[i]) {
            const EGLint keep[] = {EGL_IMAGE_PRESERVED_KHR, EGL_TRUE, EGL_NONE};
            G.image[i] = G.create(G.d, EGL_NO_CONTEXT, EGL_NATIVE_BUFFER_ANDROID, G.client(job.b), keep);
            glGenTextures(1, &G.tex[i]);
            glBindTexture(GL_TEXTURE_EXTERNAL_OES, G.tex[i]);
            glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            if (G.image[i]) G.target(GL_TEXTURE_EXTERNAL_OES, G.image[i]);
        }
        ok = ok && G.image[i];
        if (ok) {
            glBindTexture(GL_TEXTURE_EXTERNAL_OES, G.tex[i]);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glReadPixels(0, 0, PIC_W, PIC_H, GL_RGBA, GL_UNSIGNED_BYTE, px); /* returns when the GPU has done it */
            ok = glGetError() == GL_NO_ERROR && atomic_load(&uses[i]) == job.uses; /* else the game may have drawn into it */
        }
        AHardwareBuffer_release(job.b);
        const int64_t cost = now_ns() - begun;
        pthread_mutex_lock(&C.lock);
        if (!ok || job.epoch != C.epoch) { C.missed++; continue; }
        if (C.len == READY) { C.head = (C.head + 1) % READY; C.len--; C.missed++; }
        const unsigned at = (C.head + C.len++) % READY;
        C.r[at].frame = job.frame; C.r[at].arrived = job.arrived; C.r[at].cost = cost;
        memcpy(C.r[at].px, px, PIC_BYTES);
        C.copied++;
        pthread_cond_signal(&C.done);
    }
    drop_next();
    C.running = 0;
    pthread_cond_broadcast(&C.done);
    pthread_mutex_unlock(&C.lock);
    free(px);
    gl_end();
    return NULL;
}

/* Turns the parts on or off (TIMES, PICTURES). */
JNIEXPORT void JNICALL Java_dev_ctrnf_testapp_PresentProbe_on(JNIEnv* env, jclass cls, jint parts) {
    (void)env; (void)cls;
    pthread_mutex_lock(&C.lock);
    while (C.running && !(atomic_load(&what) & PICTURES)) pthread_cond_wait(&C.done, &C.lock); /* the last one is still ending */
    atomic_store(&what, parts);
    if ((parts & PICTURES) && !C.running) {
        pthread_t th;
        C.epoch++;
        C.len = 0;
        C.missed = C.copied = 0;
        C.running = pthread_create(&th, NULL, copier, NULL) == 0;
        if (C.running) pthread_detach(th);
    }
    pthread_cond_broadcast(&C.work);
    pthread_mutex_unlock(&C.lock);
}
/* Waits up to ms for the next picture: into px, with meta {frame, arrived, cost of the copy, copied, missed}. 1: there it is,
 * 0: none yet, -1: the pictures are off. */
JNIEXPORT jint JNICALL Java_dev_ctrnf_testapp_PresentProbe_picture(JNIEnv* env, jclass cls, jbyteArray px, jlongArray meta, jint ms) {
    (void)cls;
    struct timespec until;
    clock_gettime(CLOCK_REALTIME, &until);
    until.tv_nsec += (long)(ms % 1000) * 1000000;
    until.tv_sec += ms / 1000 + until.tv_nsec / 1000000000;
    until.tv_nsec %= 1000000000;
    pthread_mutex_lock(&C.lock);
    while (!C.len && C.running) if (pthread_cond_timedwait(&C.done, &C.lock, &until)) break;
    const int got = C.len ? 1 : C.running ? 0 : -1;
    if (got == 1) {
        const jlong v[5] = {(jlong)C.r[C.head].frame, C.r[C.head].arrived, C.r[C.head].cost, (jlong)C.copied, (jlong)C.missed};
        (*env)->SetByteArrayRegion(env, px, 0, PIC_BYTES, (const jbyte*)C.r[C.head].px);
        (*env)->SetLongArrayRegion(env, meta, 0, 5, v);
        C.head = (C.head + 1) % READY;
        C.len--;
    }
    pthread_mutex_unlock(&C.lock);
    return got;
}
