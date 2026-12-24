/* The player's name as the game gets it: sceUserServiceGetUserName of the loader's own code, with the 17 bytes the game has
 * for it, answered from BB_USER_NAME as the app sets it. Arguments: names that the app accepts (run.sh).
 * SPDX-License-Identifier: GPL-2.0-or-later */
#define _GNU_SOURCE
#include "runtime.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static int passed, failed;
static void check(int ok, const char *what, const char *name) { if (ok) ++passed; else { ++failed; printf("FAIL %s: \"%s\"\n", what, name); } }
typedef int32_t ABI name_fn(int32_t user, char *name, uint64_t size);
enum { ROOM = 17 }; /* the size in the game's calls: mov edx, 0x11 */

int main(int argc, char **argv) {
    name_fn *get = (name_fn *)runtime_services_resolve("1xxcMiGu2fo#libSceUserService"); /* as the game's import is bound */
    if (!get) { puts("FAIL sceUserServiceGetUserName is not there"); return 1; }
    char name[64];
    for (int i = 1; i < argc; ++i) {
        setenv("BB_USER_NAME", argv[i], 1);
        memset(name, '#', sizeof name);
        check(get(1, name, ROOM) == 0 && !strcmp(name, argv[i]), "the game gets the name", argv[i]);
        int past = 0; for (size_t k = strlen(argv[i]) + 1; k < sizeof name; ++k) past |= name[k] != '#';
        check(!past, "and not a byte more is written", argv[i]);
    }
    setenv("BB_USER_NAME", "ABCDEFGHIJKLMNOPQ", 1); memset(name, '#', sizeof name); /* why the app accepts 16 at most */
    check(get(1, name, ROOM) != 0 && name[0] == '#', "17 letters: refused, nothing written", "ABCDEFGHIJKLMNOPQ");
    setenv("BB_USER_NAME", "Ann", 1); check(get(2, name, ROOM) == 0 && !strcmp(name, "Player 2"), "the second player keeps their own", "Ann");
    printf("player_name_test: %d passed, %d failed\n", passed, failed);
    return failed != 0;
}
