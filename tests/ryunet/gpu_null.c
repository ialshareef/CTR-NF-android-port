/* For game_session.py only: a graphics chip that draws nothing, in place of tests/core/gpu_none.c of the patched OCTR, so that the game
 * itself runs on a computer without a picture. Command buffers are read as far as the game waits for them: what they write to memory and
 * the interrupts at their end are done at once, every draw and every shader is passed over. 60 pictures a second are "shown".
 * What the packets hold is as in shadPS4's Liverpool. SPDX-License-Identifier: GPL-2.0-or-later */
#define _GNU_SOURCE
#include "tests/core/gpu_none.h" /* gpu_none.c without bbgpu_resolve and bbgpu_register_kernel, made by the build */
#include <errno.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#define ABI __attribute__((sysv_abi))
typedef uint32_t u32; typedef uint64_t u64;
static u64 now_ns(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return (u64)t.tv_sec * 1000000000 + (u64)t.tv_nsec; }

/* ---- event queues ---- */
enum { USER = -11, VIDEO = -13, GFX = -14, FLIP = 6, VBLANK = 7, EOP = 0x40, QUEUES = 64, EVENTS = 64 };
typedef struct { u64 ident; int16_t filter; uint16_t flags; u32 fflags; u64 data; void *udata; } Event;
static struct Queue { int used, count; struct { Event e; int on, keep; } ev[EVENTS]; } queues[QUEUES];
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t changed;
static struct Queue *queue(int64_t eq) { return eq >= 0x7000 && eq < 0x7000 + QUEUES && queues[eq - 0x7000].used ? &queues[eq - 0x7000] : NULL; }
static ABI int eq_create(int64_t *eq, const char *name) {
    (void)name; int r = -1; pthread_mutex_lock(&lock);
    for (int i = 0; i < QUEUES && r; ++i) if (!queues[i].used) { memset(&queues[i], 0, sizeof(queues[i])); queues[i].used = 1; *eq = 0x7000 + i; r = 0; }
    pthread_mutex_unlock(&lock); return r ? (int)0x80020018 : 0;
}
static ABI int eq_delete(int64_t eq) { pthread_mutex_lock(&lock); struct Queue *q = queue(eq); if (q) q->used = 0; pthread_cond_broadcast(&changed); pthread_mutex_unlock(&lock); return q ? 0 : (int)0x80020009; }
static int add(int64_t eq, u64 id, int filter, void *udata, int keep) {
    pthread_mutex_lock(&lock); struct Queue *q = queue(eq); int r = (int)0x80020009;
    if (q) {
        int i = 0; while (i < q->count && !(q->ev[i].e.ident == id && q->ev[i].e.filter == filter)) ++i;
        if (i < EVENTS) { q->ev[i].e = (Event){.ident = id, .filter = (int16_t)filter, .flags = 1, .udata = udata}; q->ev[i].on = 0; q->ev[i].keep = keep; if (i == q->count) ++q->count; r = 0; }
    }
    pthread_mutex_unlock(&lock); return r;
}
static int drop(int64_t eq, u64 id, int filter) {
    pthread_mutex_lock(&lock); struct Queue *q = queue(eq); int r = (int)0x80020002;
    if (q) for (int i = 0; i < q->count; ++i) if (q->ev[i].e.ident == id && q->ev[i].e.filter == filter) { q->ev[i] = q->ev[--q->count]; r = 0; break; }
    pthread_mutex_unlock(&lock); return r;
}
static int fire(int64_t only, u64 id, int filter, u64 data, void *udata) {
    int n = 0; pthread_mutex_lock(&lock);
    for (int k = 0; k < QUEUES; ++k) if (queues[k].used && (only < 0 || only == 0x7000 + k)) for (int i = 0; i < queues[k].count; ++i)
        if (queues[k].ev[i].e.ident == id && queues[k].ev[i].e.filter == filter) { queues[k].ev[i].on = 1; if (filter == USER) queues[k].ev[i].e.udata = udata; else queues[k].ev[i].e.data = data; ++n; }
    pthread_cond_broadcast(&changed); pthread_mutex_unlock(&lock); return n;
}
static ABI int eq_wait(int64_t eq, Event *ev, int num, int *out, u32 *us) {
    u64 end = us ? now_ns() + (u64)*us * 1000 : 0; int n = 0;
    pthread_mutex_lock(&lock);
    for (;;) {
        struct Queue *q = queue(eq);
        if (!q) { pthread_mutex_unlock(&lock); return (int)0x80020009; }
        for (int i = 0; i < q->count && n < num; ++i) if (q->ev[i].on) { ev[n++] = q->ev[i].e; if (!q->ev[i].keep) q->ev[i].on = 0; }
        if (n || (us && now_ns() >= end)) break;
        if (us) { struct timespec t = {(time_t)(end / 1000000000), (long)(end % 1000000000)}; pthread_cond_timedwait(&changed, &lock, &t); } else pthread_cond_wait(&changed, &lock);
    }
    pthread_mutex_unlock(&lock);
    if (out) *out = n;
    return n ? 0 : (int)0x8002003c;
}
static ABI int eq_user(int64_t eq, int id) { return add(eq, (u64)id, USER, NULL, 1); }
static ABI int eq_edge(int64_t eq, int id) { return add(eq, (u64)id, USER, NULL, 0); }
static ABI int eq_user_fire(int64_t eq, int id, void *udata) { return fire(eq, (u64)id, USER, 0, udata) ? 0 : (int)0x80020002; }
static ABI int eq_user_drop(int64_t eq, int id) { return drop(eq, (u64)id, USER); }
static ABI u64 ev_id(const Event *e) { return e->ident; }
static ABI u64 ev_data(const Event *e) { return e->data; }
static ABI int ev_filter(const Event *e) { return e->filter; }
static ABI void *ev_user(const Event *e) { return e->udata; }
static ABI int gnm_add_eq(int64_t eq, u64 id, void *udata) { return add(eq, id, GFX, udata, 0); }
static ABI int gnm_drop_eq(int64_t eq, u64 id) { return drop(eq, id, GFX); }

/* ---- the screen ---- */
static struct { u64 count, time, tsc; int64_t arg; u64 submit, r0; int gc, pending, current; u32 r1; } shown = {.arg = -1, .current = -1};
static struct { int buffer; int64_t arg; } waiting[16];
static u64 vblanks;
static void *screen(void *unused) {
    (void)unused; u64 next = now_ns();
    for (;;) {
        next += 16683350; struct timespec t = {(time_t)(next / 1000000000), (long)(next % 1000000000)};
        clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, &t, NULL);
        int flipped = 0; int64_t arg = 0;
        pthread_mutex_lock(&lock);
        ++vblanks;
        if (shown.pending) {
            shown.current = waiting[0].buffer; arg = shown.arg = waiting[0].arg; ++shown.count; shown.time = shown.tsc = now_ns() / 1000; flipped = 1;
            memmove(waiting, waiting + 1, sizeof(waiting) - sizeof(*waiting)); --shown.pending;
            if (shown.count == 1 || shown.count % 600 == 0) { printf("Null graphics: %llu pictures\n", (unsigned long long)shown.count); fflush(stdout); }
        }
        pthread_cond_broadcast(&changed); pthread_mutex_unlock(&lock);
        fire(-1, VBLANK, VIDEO, vblanks << 16, NULL);
        if (flipped) fire(-1, FLIP, VIDEO, (u64)arg << 16, NULL);
    }
    return NULL;
}
static int flip(int buffer, int64_t arg) {
    pthread_mutex_lock(&lock); int r = (int)0x80290012;
    while (shown.pending >= 3) pthread_cond_wait(&changed, &lock);
    waiting[shown.pending].buffer = buffer; waiting[shown.pending++].arg = arg; r = 0;
    pthread_mutex_unlock(&lock); return r;
}
static ABI int vo_open(int user, int bus, int index, const void *p) { (void)user; (void)bus; (void)index; (void)p; static int once; pthread_t t; if (!once++) pthread_create(&t, NULL, screen, NULL); return 1; }
static ABI int vo_flip(int h, int buffer, int mode, int64_t arg) { (void)h; (void)mode; return flip(buffer, arg); }
static ABI int vo_status(int h, void *to) { (void)h; pthread_mutex_lock(&lock); memcpy(to, &shown, sizeof(shown)); pthread_mutex_unlock(&lock); return 0; }
static ABI int vo_vblank(int h) { (void)h; pthread_mutex_lock(&lock); u64 was = vblanks; while (vblanks == was) pthread_cond_wait(&changed, &lock); pthread_mutex_unlock(&lock); return 0; }
static ABI int vo_add_flip(int64_t eq, int h, void *u) { (void)h; return add(eq, FLIP, VIDEO, u, 0); }
static ABI int vo_add_vblank(int64_t eq, int h, void *u) { (void)h; return add(eq, VBLANK, VIDEO, u, 0); }
static ABI int vo_size(int h, u32 *s) { (void)h; memset(s, 0, 48); s[0] = s[2] = 1280; s[1] = s[3] = 720; *(u64 *)(s + 4) = 3; ((float *)s)[6] = 50; return 0; }
static ABI int vo_can(int h, u64 *c) { (void)h; *c = 0; return 0; }
static ABI void vo_attribute(u32 *a, u32 format, u32 tiling, u32 aspect, u32 w, u32 h, u32 pitch) { memset(a, 0, 40); a[0] = format; a[1] = tiling; a[2] = aspect; a[3] = w; a[4] = h; a[5] = pitch; }

/* ---- command buffers ---- */
static inline u64 at(u32 lo, u32 hi) { return (u64)(hi & 0xffff) << 32 | (lo & ~3u); }
static void store(u64 to, u32 how, u32 lo, u32 hi) {
    if (!to || !how) return;
    if (how == 1) __atomic_store_n((u32 *)to, lo, __ATOMIC_RELEASE);
    else { u64 v = how == 2 ? (u64)hi << 32 | lo : now_ns() / 10; memcpy((void *)to, &v, 8); }
}
static u64 seen[256];
static void run(const u32 *p, u64 n, int pipe) {
    for (const u32 *end = p + n; p < end;) {
        u32 h = *p;
        if (h >> 30 == 2) { ++p; continue; }
        if (h >> 30 != 3) { static int told; if (told++ < 8) printf("Null graphics: packet %08x, %ld words left unread\n", h, (long)(end - p)); return; }
        u32 op = h >> 8 & 255, size = (h >> 16 & 0x3fff) + 2; const u32 *b = p + 1;
        __atomic_fetch_add(&seen[op], 1, __ATOMIC_RELAXED);
        if (p + size > end) return;
        switch (op) {
        case 0x3f: case 0x33: run((const u32 *)at(b[0], b[1]), b[2] & 0xfffff, pipe); break; /* another buffer */
        case 0x47: store(at(b[1], b[2]), b[2] >> 29, b[3], b[4]); if (b[2] >> 24 & 3) fire(-1, EOP, GFX, EOP, NULL); break; /* end of pipe */
        case 0x49: store(at(b[2], b[3]), b[1] >> 29, b[4], b[5]); if (b[1] >> 24 & 7) fire(-1, pipe < 0 ? EOP : pipe, GFX, pipe < 0 ? EOP : pipe, NULL); break; /* release memory */
        case 0x48: if (b[2] >> 29 == 2) store(at(b[1], b[2]), 1, b[3], 0); break; /* end of shader */
        case 0x46: if (size >= 4 && (b[0] >> 8 & 15) == 1 && b[2] & 0xffff) for (int i = 0; i < 8; ++i) ((u64 *)at(b[1], b[2]))[i * 2] = 1ull << 63; break; /* what was seen: nothing */
        case 0x37: if ((b[0] >> 8 & 15) == 5 || (b[0] >> 8 & 15) == 2) for (u32 i = 0; i + 4 < size; ++i) ((u32 *)at(b[1], b[2]))[b[0] >> 16 & 1 ? 0 : i] = b[3 + i]; break;
        case 0x50: { /* copy */
            u32 from = b[0] >> 29 & 3, to = b[0] >> 20 & 3, bytes = b[5] & 0x1fffff; char *d = (char *)((u64)b[4] << 32 | b[3]);
            if ((to != 0 && to != 3) || b[5] >> 26 & 3 || !b[4]) break; /* or one of the chip's registers; the game's memory starts far above 4 GB */
            if (from == 2) for (u32 i = 0; i + 4 <= bytes; i += 4) memcpy(d + i, &b[1], 4);
            else if (from != 1) memmove(d, (char *)((u64)b[2] << 32 | b[1]), bytes);
            else memset(d, 0, bytes); /* the chip's own memory: counters of nothing */
            break; }
        }
        p += size;
    }
}
static pthread_mutex_t submitting = PTHREAD_MUTEX_INITIALIZER;
static ABI int submit(u32 count, u32 **dcb, u32 *bytes, u32 **ccb, u32 *cbytes) {
    pthread_mutex_lock(&submitting);
    for (u32 i = 0; i < count; ++i) { if (ccb && ccb[i] && cbytes) run(ccb[i], cbytes[i] / 4, -1); run(dcb[i], bytes[i] / 4, -1); }
    pthread_mutex_unlock(&submitting); return 0;
}
static ABI int submit_w(u32 w, u32 count, u32 **dcb, u32 *bytes, u32 **ccb, u32 *cbytes) { (void)w; return submit(count, dcb, bytes, ccb, cbytes); }
static ABI int submit_flip(u32 count, u32 **dcb, u32 *bytes, u32 **ccb, u32 *cbytes, u32 vo, u32 buffer, u32 mode, int64_t arg) {
    (void)vo; (void)mode;
    u32 *p = dcb[count - 1] + bytes[count - 1] / 4 - 64, kind = p[1], lo = p[2], hi = p[3], value = p[4]; /* "prepare flip": the last 64 words */
    int r = submit(count, dcb, bytes, ccb, cbytes);
    if (p[0] == 0xc03e1000 && (kind == 0x68750778 || kind == 0x68750781)) store(at(lo, hi), 1, value, 0);
    if (p[0] == 0xc03e1000 && (kind == 0x68750780 || kind == 0x68750781)) fire(-1, EOP, GFX, EOP, NULL);
    flip((int)buffer, arg); return r;
}
static ABI int submit_flip_w(u32 w, u32 count, u32 **dcb, u32 *bytes, u32 **ccb, u32 *cbytes, u32 vo, u32 buffer, u32 mode, int64_t arg) { (void)w; return submit_flip(count, dcb, bytes, ccb, cbytes, vo, buffer, mode, arg); }
static struct { u32 *base, size, at, *read; int pipe; } rings[64]; static int ring_count;
static ABI int map(u32 pipe, u32 q, u32 *base, u32 size, u32 *read) { (void)q; if (ring_count == 64) return -1; rings[ring_count].base = base; rings[ring_count].size = size; rings[ring_count].read = read; rings[ring_count].pipe = (int)pipe; *read = 0; return ++ring_count; }
static ABI void ding(u32 id, u32 to) {
    if (!id || id > (u32)ring_count) return;
    pthread_mutex_lock(&submitting);
    u32 from = rings[id - 1].at;
    if (to != from) {
        if (to < from) { run(rings[id - 1].base + from, rings[id - 1].size - from, rings[id - 1].pipe); from = 0; }
        run(rings[id - 1].base + from, to - from, rings[id - 1].pipe);
        rings[id - 1].at = to; *rings[id - 1].read = to;
    }
    pthread_mutex_unlock(&submitting);
}
static ABI void ding_w(u32 id, u32 to, u64 w) { (void)w; ding(id, to); }
static ABI int fill(u32 *cmd, u32 size) { if (!cmd || !size || size > 0x4000) return -1; if (size == 1) *cmd = 0x80000000; else *cmd = 0xc0001000 | (size - 2) << 16; return 0; }
static ABI u32 fill_all(u32 *cmd, u32 size) { if (size < 0x100) return 0; fill(cmd, 0x100); return 0x100; }
static ABI int zero(void) { return 0; }
static ABI int yes(void) { return 1; }
static ABI u32 offchip(void) { return 0x800000; }
static ABI u64 factors(void) { return 0xff0000000ull; }
static ABI int same(int i) { return i; }
static ABI int stream(u64 p, u32 *s) { (void)p; if (s) *s = 1; return 0; }
static ABI int begin(u32 s, u64 *w) { (void)s; if (w) *w = 1; return 0; }

static const struct { const char *name; void *f; } known[] = {
    {"D0OdFMjp46I", eq_create}, {"jpFjmgAC5AE", eq_delete}, {"fzyMKs9kim0", eq_wait}, {"4R6-OvI2cEA", eq_user}, {"WDszmSbWuDk", eq_edge}, {"F6e0kwo4cnk", eq_user_fire},
    {"LJDwdSNTnDg", eq_user_drop}, {"mJ7aghmgvfc", ev_id}, {"kwGyyjohI50", ev_data}, {"23CPPI1tyBY", ev_filter}, {"vz+pg2zdopI", ev_user},
    {"Up36PTk687E", vo_open}, {"U46NwOiJpys", vo_flip}, {"SbU3dwp80lQ", vo_status}, {"j6RaAUlaLv0", vo_vblank}, {"HXzjK9yI30k", vo_add_flip}, {"Xru92wHJRmg", vo_add_vblank},
    {"6kPnj51T62Y", vo_size}, {"kGVLc3htQE8", vo_can}, {"i6-sR91Wt-4", vo_attribute},
    {"b0xyllnVY-I", gnm_add_eq}, {"PVT+fuoS9gU", gnm_drop_eq}, {"UoYY0DWMC0U", ev_data}, {"zwY0YV91TTI", submit}, {"jRcI8VcgTz4", submit_w}, {"xbxNatawohc", submit_flip},
    {"Ga6r7H6Y0RI", submit_flip_w}, {"29oKvKXzEZo", map}, {"A+uGq+3KFtQ", map}, {"bX5IbRvECXk", ding}, {"byXlqupd8cE", ding_w}, {"b08AgtPlHPg", yes},
    {"5udAm+6boVg", stream}, {"ihxrbsoSKWc", begin}, {"yb2cRhagD1I", fill_all}, {"im2ZuItabu4", fill_all}, {"nF6bFRUBRAU", fill_all},
    {"FFVZcCu3zWU", offchip}, {"ln33zjBrfjk", factors}, {"26PM5Mzl8zc", same}, {"RU74kek-N0c", same}, {"Kl0Z3LH07QI", same},
};
/* what puts its packets into the game's own buffer: (words, how many, ...) */
static const char packets[] = "ffrNQOshows Kx-h-nWQJ8A X9Omw9dwv5M +AFvOEXrKJk FUHG8sQ3R58 UJwNuMBcUAk vckdzbQ46SI 5uFKckiJYRM cFCp0NX8wf0 gAhCn6UiU4Y XiyzNZ9J4nQ- VJNjFtqiF5w 0BzLGljcwBo "
    "Z43vKp5k7r0 wED4ZXCFJT0 HlTPoZ-oY7Y GGsn7jMTxw4 ED9-Fjr8Ta4 thbPcG7E7qk oYM+YzfCm2Y 4v+otIIdjqg nLM2i2+65hA GNlx+y7xPdE mLVL7N7BVBg V31V01UiScY NfvOrNzy6sk 7qZVNgEu+SY aPIZJTXC+cU W1Etj-jlW7Y jiItzS6+22g 1qXLHIpROPE MYRtYhojKdA ";
void bbgpu_register_kernel(void) { pthread_condattr_t a; pthread_condattr_init(&a); pthread_condattr_setclock(&a, CLOCK_MONOTONIC); pthread_cond_init(&changed, &a); }
uintptr_t bbgpu_resolve(const char *name) {
    char id[16]; size_t n = strcspn(name, "#");
    if (n != 11) return 0;
    memcpy(id, name, n); id[n] = 0;
    for (size_t i = 0; i < sizeof(known) / sizeof(*known); ++i) if (!strcmp(id, known[i].name)) return (uintptr_t)known[i].f;
    strcat(id, " ");
    if (strstr(packets, id)) return (uintptr_t)fill;
    return strstr(name, "#libSceGnmDriver") || strstr(name, "#libSceVideoOut") ? (uintptr_t)zero : 0;
}
