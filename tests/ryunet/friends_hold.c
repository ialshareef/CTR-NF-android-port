/* Preloaded in friends_test.py only: a loader started with BB_START_ONLY=1 ends before the game's own code; this keeps it for
 * the test instead, starts what the game's sceNetInit starts, and asks for system events as the game does. */
#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/syscall.h>
void _exit(int code) {
    void (*start)(void) = (void (*)(void))dlsym(RTLD_DEFAULT, "runtime_friends_start");
    uintptr_t (*find)(const char *, int) = (uintptr_t (*)(const char *, int))dlsym(RTLD_DEFAULT, "runtime_resolve");
    typedef int (__attribute__((sysv_abi)) *Ask)(void *);
    const char *seconds = getenv("HOLD_SECONDS");
    /* the game imports them by these numbers: sceSystemServiceGetStatus, sceSystemServiceReceiveEvent */
    if (!code && start && find && seconds) {
        Ask status = (Ask)find("rPo6tV8D9bM#libSceSystemService", 0), event = (Ask)find("656LMQSrg6U#libSceSystemService", 0);
        if (!status || !event) { puts("HOLD: no system events"); fflush(NULL); syscall(SYS_exit_group, 3); }
        start();
        for (int i = 0; i < atoi(seconds) * 5; ++i) {
            unsigned char e[8192] = {0};
            int count = 0;
            if (!status(e)) memcpy(&count, e, 4);
            if (count && !event(e)) { char session[46]; memcpy(session, e + 4, 45); session[45] = 0; printf("GAME invited to %s\n", session); }
            fflush(NULL);
            usleep(200000);
        }
    }
    fflush(NULL);
    syscall(SYS_exit_group, code);
    __builtin_unreachable();
}
