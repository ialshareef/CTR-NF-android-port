/* Sticky Hold's side in the loader (patch 0021): the game's data laid out in memory as the game has it in each of its
 * screens, and the pad as the game reads it (scePadReadState), fed by the pad file as the app writes it. Made-up data:
 * no game files. With arguments, also that both real executables are recognised (boot-linked.bin, only read).
 * SPDX-License-Identifier: GPL-2.0-or-later */
#define _GNU_SOURCE
#include "runtime.h"
#include "runtime_race_state.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>

static int passed, failed;
static void check(int ok, const char *what, const char *where) { if (ok) ++passed; else { ++failed; printf("FAIL %s: %s\n", where, what); } }

void runtime_restart(void) { abort(); } /* the loader's main file has it; not linked here */
enum { SIZE = 0x2f72000, CROSS = 0x4000, DOWN = 0x40, R1 = 0x800, L2 = 0x100, OPTIONS = 0x8 };
static unsigned char *image;
static char *heap; static size_t used;
static void *make(size_t n) { void *p = heap + used; used += (n + 15) & ~(size_t)15; if (used > 1 << 20) abort(); return p; }
#define AT(p, o, t) (*(t *)((char *)(p) + (o)))
static void *list(int n, void **items) {
    void *l = make(0x28), **a = make(sizeof(void *) * (size_t)(n + 1));
    memcpy(a, items, sizeof(void *) * (size_t)n);
    AT(l, 0xc, int32_t) = n; AT(l, 0x20, void **) = a;
    return l;
}
static void *handle(void *object) { void *h = make(0x30); AT(h, 0x28, void *) = object; return h; }

/* the pieces the screens differ in */
static struct { void *game, *frame, *timer, *racer, *player, *clock, *kart_slot, *entity, *kart_handle; } g;
static void build(int usa) {
    memset(image, 0, SIZE); memset(heap, 0, 1 << 20); used = 0; memset(&g, 0, sizeof g);
    AT(image, 0x2592f98, void *) = image + (usa ? 0xf2e930 : 0xf2e920);
    g.game = make(0x1000); g.frame = make(0x40);
    AT(image, 0x2acde48, void *) = g.game; AT(image, 0x2ab4100, void *) = g.frame;
    /* the level's world: the entity table, and in it the entity with the race clock among other components */
    static char vt[64];
    g.timer = make(0x20); AT(g.timer, 0, void *) = vt;
    void *other = make(0x30); AT(other, 0, void *) = vt;
    g.clock = make(0x50); AT(g.clock, 0, void *) = image + 0x2592f98; AT(g.clock, 0x28, void *) = g.timer;
    g.entity = make(0x40); AT(g.entity, 0x18, void *) = list(3, (void *[]){other, NULL, g.clock});
    void *table = make(0x40); uint16_t *generation = make(16); void **entities = make(64);
    entities[5] = g.entity; generation[5] = 5 | 0x8000;
    void *generations = make(0x28); AT(generations, 0xc, int32_t) = 8; AT(generations, 0x20, void *) = generation;
    AT(table, 0x28, void *) = generations; AT(table, 0x20, void *) = entities;
    AT(image, 0x2a92880, void *) = table; AT(image, 0x2a922d0, uint32_t) = 0;
    AT(image, 0x2a92888, uint32_t) = 5 | 0x8000; AT(image, 0x2a92868, uint8_t) = 1;
    /* the karts, the player's behind a handle to a handle, and the racers */
    void *kart = make(0x40), *between = make(0x20), *ai = make(0x40), *karts = make(0x60);
    AT(between, 0x10, void *) = handle(kart);
    g.kart_handle = handle(between); AT(g.kart_handle, 0, uint32_t) = 0x20000000;
    g.kart_slot = make(0x20); AT(g.kart_slot, 0x10, void *) = g.kart_handle;
    AT(karts, 0x10, void *) = g.kart_slot; AT(image, 0x2ac57c0, void *) = karts;
    void *rival = make(0x100); AT(rival, 0x20, void *) = handle(ai); AT(rival, 0x8c, uint8_t) = 1;
    g.player = make(0x40); g.racer = make(0x100);
    AT(g.racer, 0x20, void *) = handle(kart); AT(g.racer, 0x10, void *) = handle(g.player);
    void *racers = make(0x20); AT(racers, 0x10, void *) = list(2, (void *[]){rival, g.racer});
    AT(image, 0x2ad4b70, void *) = racers;
    AT(g.game, 0xd4c, int32_t) = 1; AT(g.timer, 0x14, uint8_t) = 1; /* a single race, after GO */
}

/* ---- the game's screens ---- */
static void racing(void) { }
static void no_world(void) { AT(image, 0x2a92868, uint8_t) = 0; }
static void main_menu(void) { AT(g.game, 0xd4c, int32_t) = 0; AT(g.clock, 0, void *) = NULL; AT(image, 0x2ac57c0, void *) = NULL; }
static void character(void) { AT(g.clock, 0, void *) = image; AT(g.kart_slot, 0x10, void *) = NULL; } /* the mode is chosen, a kart may stand there */
static void track(void) { AT(g.entity, 0x18, void *) = NULL; }
static void loading(void) { no_world(); AT(image, 0x2ad4b70, void *) = NULL; }
static void loading_old(void) { AT(image, 0x2a92888, uint32_t) = 6 | 0x8000; }        /* the race's data still there, its world gone */
static void clock_removed(void) { AT(g.clock, 0x20, uint8_t) = 0x10; }
static void countdown(void) { AT(g.timer, 0x14, uint8_t) = 0; }
static void paused(void) { AT(g.frame, 0x28, uint8_t) = 1; }
static void results(void) { AT(g.racer, 0x8c, uint8_t) = 1; }
static void results_paused(void) { results(); paused(); }
static void demo(void) { AT(g.racer, 0x10, void *) = NULL; }                       /* a kart the computer drives */
static void guest(void) { AT(g.player, 0x20, int32_t) = 9; }
static void battle(void) { AT(g.game, 0xd4c, int32_t) = 11; }
static void hub(void) { AT(g.game, 0xd4c, int32_t) = 7; }
static void freeze(void) { AT(g.timer, 0x15, uint8_t) = 1; }                         /* a relic race's clock stands still for a crate: play goes on */
static void unresolved(void) { AT(g.kart_handle, 0, uint32_t) = 0x10000000; }
static void bad_pointer(void) { AT(image, 0x2ad4b70, void *) = (void *)(uintptr_t)0x7000000001ull; }
static void bad_list(void) { AT(AT(g.entity, 0x18, void *), 0xc, int32_t) = 0x7fffffff; }
static const struct { const char *name; void (*set)(void); int racing; } SCREENS[] = {
    {"start of the program", no_world, 0}, {"main menu", main_menu, 0}, {"character selection", character, 0}, {"track selection", track, 0},
    {"loading screen", loading, 0}, {"loading, the last race's data still there", loading_old, 0}, {"the clock is being taken away", clock_removed, 0},
    {"countdown", countdown, 0}, {"race", racing, 1}, {"relic race, clock frozen", freeze, 1}, {"pause menu", paused, 0}, {"finish and results", results, 0},
    {"results, paused", results_paused, 0}, {"a race the computer drives", demo, 0}, {"a racer who is no player here", guest, 0}, {"battle", battle, 0}, {"adventure hub", hub, 0},
    {"a handle not resolved yet", unresolved, 0}, {"a pointer to nothing", bad_pointer, 0}, {"a list that is none", bad_list, 0},
};
enum { N = sizeof SCREENS / sizeof *SCREENS, RACE = 8 };
static void show(int i) { build(1); SCREENS[i].set(); }

/* ---- the pad ---- */
static char path[256];
static void app(const char *words) { /* as Controls.put: a new file in the old one's place */
    char next[300]; snprintf(next, sizeof next, "%s.new", path);
    FILE *f = fopen(next, "w"); fprintf(f, "%s lx=128 ly=128 rx=128 ry=128\n", words); fclose(f); rename(next, path);
}
/* scePadInit, scePadOpen, scePadReadState by the names the game imports them under (src/import_names.inc) */
typedef int32_t ABI read_fn(int32_t, void *); typedef int32_t ABI init_fn(void); typedef int32_t ABI open_fn(int32_t, int32_t, int32_t, const void *);
static struct { uint32_t buttons; uint8_t sticks[4], l2, r2, rest[256]; } data;
static uint32_t pad(void) {
    usleep(1100); /* the file is looked at once a millisecond */
    memset(&data, 0, sizeof data);
    ((read_fn *)runtime_pad_resolve("YndgXqQVV7c"))(1, &data);
    return data.buttons;
}
static uint32_t state;
static uint32_t rnd(uint32_t n) { state = state * 1103515245u + 12345u; return (state >> 16) % n; }

/* A real executable: its image as the loader has it after the relocations, wherever it lies */
static void real(const char *file) {
    FILE *f = fopen(file, "rb"); uint64_t h[12], n;
    if (!f || fread(h, 8, 12, f) != 12 || memcmp(h, "BBPROBE5", 8)) { check(0, "cannot be read", file); if (f) fclose(f); return; }
    fread(&n, 8, 1, f); fseek(f, (long)(56 * n), SEEK_CUR); fread(&n, 8, 1, f); fseek(f, (long)(24 * n + 24 * h[3] + 128 * h[5]), SEEK_CUR);
    unsigned char *at = mmap(NULL, h[1], PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
    uint64_t (*r)[4] = malloc(32 * h[4]);
    size_t ok = fread(r, 32, h[4], f) == h[4] && fread(at, 1, h[1], f) == h[1]; fclose(f);
    for (uint64_t i = 0; ok && i < h[4]; ++i) if (!r[i][1]) *(uint64_t *)(at + r[i][0]) = (uint64_t)(uintptr_t)at + r[i][2];
    int out = dup(1); fflush(stdout); FILE *t = tmpfile(); dup2(fileno(t), 1);
    runtime_race_state_start(at, h[1]); const int look = runtime_race_state_look();
    fflush(stdout); dup2(out, 1); close(out); rewind(t); char line[400] = ""; line[fread(line, 1, sizeof line - 1, t)] = 0; fclose(t);
    check(ok && strstr(line, "not racing (no race)") != NULL, line, file); check(look == 0, "before the game runs: no race", file);
    /* the pause byte is where the main loop writes it: mov rax,[frame]; mov cl,[rax+0x28]; add rax,0x28; test bl,bl */
    const unsigned char *p = at + 0x9f3fc2;
    check(!memcmp(p, "\x48\x8b\x05", 3) && p + 7 + *(int32_t *)(p + 3) == at + 0x2ab4100 && !memcmp(p + 7, "\x8a\x48\x28\x48\x83\xc0\x28\x84\xdb", 9), "the main loop's pause byte", file);
    munmap(at, h[1]); free(r);
}

int main(int argc, char **argv) {
    setvbuf(stdout, NULL, _IOLBF, 0);
    image = mmap(NULL, SIZE, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0); heap = calloc(1, 1 << 20);
    snprintf(path, sizeof path, "/tmp/ctrnf-pad-%d", (int)getpid());
    setenv("BB_PAD_FILE", path, 1); setenv("BB_PAD_QUIET", "1", 1);
    ((init_fn *)runtime_pad_resolve("hv1luiJrqQM"))(); ((open_fn *)runtime_pad_resolve("xk0AcarP3V4"))(1, 0, 0, NULL);

    for (int usa = 0; usa < 2; ++usa) { build(usa); runtime_race_state_start(image, SIZE); check(runtime_race_state_look() == 1, "recognised", usa ? "USA" : "Europe"); }
    build(1); AT(image, 0x2592f98, void *) = image + 0x1000; runtime_race_state_start(image, SIZE); check(runtime_race_state_look() == 0, "another version: never racing", "start"); check(runtime_race_state_screen() == 0, "and never a word that would hide the buttons", "start");
    build(1); runtime_race_state_start(image, 0x100000); check(runtime_race_state_look() == 0, "another program: never racing", "start");
    app("hold=cross down"); check(pad() == DOWN, "nothing held there, D-pad down as always", "another program");
    build(1); runtime_race_state_start(image, SIZE);

    for (int i = 0; i < N; ++i) {
        const char *s = SCREENS[i].name; const int on = SCREENS[i].racing;
        show(i); check(runtime_race_state_look() == on, "racing or not", s);
        app(""); pad(); app("hold=cross hold=l2");
        uint32_t b = pad(); check(b == (on ? CROSS | L2 : 0u), "held buttons count only in a race", s); check(data.l2 == (on ? 255 : 0), "and L2's travel", s);
        app("down"); check(pad() == DOWN, "D-pad down pressed", s); app(""); check(pad() == 0, "D-pad down released", s); app("down"); check(pad() == DOWN, "and again", s);
        app("down hold=down"); check(pad() == DOWN, "D-pad down under a finger", s); app("hold=down"); check(pad() == (on ? DOWN : 0u), "a held D-pad down does not go on outside a race", s);
        app("cross options"); check(pad() == (CROSS | OPTIONS), "fingers work as always", s);
        /* a race with X held turns into this screen: gone at the game's first look, before the app has said anything */
        app("tilt=200 lx=128"); pad(); check(data.sticks[0] == (on ? 200 : 128), "the phone's tilt steers only in a race", s);
        app("tilt=900"); pad(); check(data.sticks[0] == (on ? 255 : 128), "never past the end", s);
        app(""); pad();
        if (on) continue;
        show(RACE); app("r1"); pad(); app("hold=cross r1"); check(pad() == (CROSS | R1), "held in the race", s);
        show(i); check(pad() == R1, "gone at the first look, the finger's button stays", s);
        show(RACE); check(pad() == R1, "back in the race: not held again by itself", s);
        app("hold=cross hold=down"); check(pad() == (CROSS | DOWN), "held again when asked", s); app(""); check(pad() == 0, "let go", s);
        app("tilt=10 lx=128"); pad(); check(data.sticks[0] == 10, "tilted in the race", s); show(i); pad(); check(data.sticks[0] == 128, "not at the first look after it", s); show(RACE); pad(); check(data.sticks[0] == 128, "nor back in it until told again", s); app(""); pad();
    }
    /* which buttons the app draws: told only after a while in a menu, a scene or a loading screen, and at once when play goes on */
    enum { PLAY, MENU, SCENE, LOADING };
    static const struct { const char *name; int is; } SHOWN[] = {{"start of the program", LOADING}, {"loading screen", LOADING}, {"loading, the last race's data still there", LOADING},
        {"main menu", MENU}, {"character selection", MENU}, {"track selection", MENU}, {"the clock is being taken away", MENU}, {"pause menu", MENU}, {"finish and results", MENU}, {"results, paused", MENU},
        {"a list that is none", MENU}}; /* no clock is found */
    /* between the two videos of the start there is a moment without one: no menu may be told in it */
    build(1); track(); runtime_race_state_start(image, SIZE); runtime_cinematic_video(1);
    for (int n = 0; n < 40; ++n) { runtime_race_state_look(); usleep(10000); } check(runtime_race_state_screen() == SCENE, "a scene", "two videos");
    runtime_cinematic_video(-1); for (int n = 0; n < 100; ++n) runtime_race_state_look(); usleep(100000); runtime_race_state_look(); check(runtime_race_state_screen() == SCENE, "still, for a moment", "two videos");
    for (int n = 0; n < 40; ++n) { runtime_race_state_look(); usleep(10000); } check(runtime_race_state_screen() == MENU, "then the menu", "two videos");
    runtime_race_state_ms = 0;
    build(1); runtime_race_state_start(image, SIZE); check(runtime_race_state_screen() == LOADING, "loading, until the first look", "start");
    for (int i = 0; i < N; ++i) {
        const char *s = SCREENS[i].name; int is = PLAY;
        for (size_t k = 0; k < sizeof SHOWN / sizeof *SHOWN; ++k) if (!strcmp(s, SHOWN[k].name)) is = SHOWN[k].is;
        build(1); runtime_race_state_start(image, SIZE); show(RACE); runtime_race_state_look(); show(i);
        for (int n = 0; n < 11; ++n) runtime_race_state_look();
        check(runtime_race_state_screen() == PLAY, "not told yet", s);
        runtime_race_state_look(); check(runtime_race_state_screen() == is, "what it is", s);
        /* a video over it, and its end */
        runtime_cinematic_video(1); for (int n = 0; n < 12; ++n) runtime_race_state_look();
        check(runtime_race_state_screen() == (i == RACE || !strcmp(s, "relic race, clock frozen") ? PLAY : SCENE), "a video", s);
        runtime_cinematic_video(-1); for (int n = 0; n < 12; ++n) runtime_race_state_look(); check(runtime_race_state_screen() == is, "the video is over", s);
        show(RACE); runtime_race_state_look(); check(runtime_race_state_screen() == PLAY, "a race at once", s);
    }
    #define LOOKS(k) for (int n = 0; n < (k); ++n) runtime_race_state_look()
    for (int mode = 7; mode <= 13; mode += 2) {
        const char *s = mode == 7 ? "hub" : "battle";
        build(1); AT(g.game, 0xd4c, int32_t) = mode; LOOKS(30); check(runtime_race_state_screen() == PLAY, "the sticks are needed", s);
        AT(g.frame, 0x28, uint8_t) = 1; LOOKS(30); check(runtime_race_state_screen() == MENU, "its pause menu", s);
        AT(g.kart_slot, 0x10, void *) = NULL; LOOKS(30); check(runtime_race_state_screen() == LOADING, "the kart is not there yet", s);
    }
    /* after leaving a battle its mode stays: the menus (no kart) and the character page (one stands there) have no race clock, a battle has.
       Seen on the phone; the hub has none either, but the game takes its mode back when it is left */
    for (int mode = 9; mode <= 13; ++mode) {
        build(1); AT(g.game, 0xd4c, int32_t) = mode; AT(g.clock, 0, void *) = NULL; LOOKS(30); check(runtime_race_state_screen() == MENU, "the character page after it", "battle");
        AT(g.kart_slot, 0x10, void *) = NULL; LOOKS(30); check(runtime_race_state_screen() == MENU, "the menus after it", "battle");
        build(1); AT(g.game, 0xd4c, int32_t) = mode; AT(g.timer, 0x14, uint8_t) = 0; LOOKS(30); check(runtime_race_state_screen() == PLAY, "its countdown", "battle");
    }
    build(1); hub(); AT(g.clock, 0, void *) = NULL; LOOKS(30); check(runtime_race_state_screen() == PLAY, "has no clock", "hub");
    /* the game's cutscenes: before a race (the flight over the track), in the hub; not while paused, nor behind the results */
    void *manager = NULL, *scene = NULL;
    #define PLAYS(flyby) do { manager = make(0x120); scene = make(0x40); AT(scene, 0x30, uint8_t) = (flyby); AT(manager, 0xa0, void *) = scene; AT(image, 0x2ab67f0, void *) = manager; } while (0)
    build(1); countdown(); PLAYS(1); LOOKS(11); check(runtime_race_state_screen() != SCENE, "not told yet", "fly-over"); LOOKS(1); check(runtime_race_state_screen() == SCENE, "a scene", "fly-over");
    AT(manager, 0xa0, void *) = NULL; LOOKS(1); check(runtime_race_state_screen() == PLAY, "the countdown at once", "fly-over");
    build(1); hub(); PLAYS(0); LOOKS(12); check(runtime_race_state_screen() == SCENE, "a scene", "hub"); paused(); LOOKS(12); check(runtime_race_state_screen() == MENU, "paused in it", "hub");
    build(1); results(); PLAYS(0); LOOKS(12); check(runtime_race_state_screen() == MENU, "the results need their buttons", "podium");
    build(1); PLAYS(0); LOOKS(12); check(runtime_race_state_screen() == PLAY, "a race stays one", "a scene while racing");
    build(1); hub(); PLAYS(0); AT(manager, 0xa0, void *) = (void *)(uintptr_t)0x7000000001ull; LOOKS(12); check(runtime_race_state_screen() == PLAY, "a pointer to nothing", "hub");
    build(1); countdown(); paused(); AT(g.kart_slot, 0x10, void *) = NULL; LOOKS(12); check(runtime_race_state_screen() == LOADING, "the grid is being filled", "loading a race");
    build(1); countdown(); paused(); LOOKS(12); check(runtime_race_state_screen() == MENU, "paused in the countdown", "countdown");
    build(1); AT(image, 0x2acde48, void *) = (void *)(uintptr_t)0x7000000001ull; LOOKS(30); check(runtime_race_state_screen() == PLAY, "not read: all the buttons", "a pointer to nothing");
    build(1); runtime_race_state_start(image, SIZE);
    /* any order of screens and words */
    state = 20261223; int bad = 0, held = 0;
    for (int n = 0; n < 3000; ++n) {
        const int i = (int)rnd(N); static int before = -1; show(i);
        const int on = SCREENS[i].racing; if (on != before) { pad(); before = on; }
        const int down = (int)rnd(2), hold = (int)rnd(2); char words[64]; snprintf(words, sizeof words, "%s %s n%d", down ? "down" : "", hold ? "hold=cross" : "", n);
        app(words); const uint32_t b = pad(); held += (b & CROSS) != 0;
        if (b != ((down ? DOWN : 0u) | (hold && on ? CROSS : 0u))) ++bad;
    }
    check(!bad && held > 50, "3000 random screens and touches", "random");
    for (int i = 1; i < argc; ++i) real(argv[i]);
    unlink(path);
    printf("race_state_test: %d passed, %d failed\n", passed, failed);
    fflush(stdout); _exit(failed ? 1 : 0);
}
