/* Loads libbbgpu.so in a process of ours and starts it (bbgpu_init: Vulkan instance and device, presenter,
 * command processor) without a game. The runtime_* functions the library takes from the game loader are
 * stand-ins: setters do nothing, clocks work, anything that needs guest memory ends the test and names itself
 * (stubs.inc, made by build-load-test.sh from the library's undefined symbols). */
#include <errno.h>
#include <setjmp.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include "bbgpu.h"

__thread sigjmp_buf *runtime_fault_recover;
uint32_t runtime_disabled_optimizations;
uint64_t runtime_experiment_bits;
/* Variables of the loader that OCTR's library writes or reads (BBA's has neither). */
void (*runtime_thread_started_hook)(const char *name);
volatile int runtime_restarting;
int runtime_cinematic_mode(void) { return 0; } /* as the loader: no video plays */
static const uint64_t generation;
static uint64_t ns(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC,&t); return (uint64_t)t.tv_sec*1000000000u+(uint64_t)t.tv_nsec; }
uint64_t runtime_tsc_frequency(void) { return 1000000000; }
uint64_t runtime_process_time_us(void) { return ns()/1000; }
uint64_t runtime_process_time_counter(void) { return ns(); }
int32_t *runtime_errno(void) { return &errno; }
const uint64_t *runtime_memory_generation(void) { return &generation; }
static __attribute__((noreturn)) void needs_game(const char *name) {
    printf("FAIL  %s was called: it needs the game's runtime\n",name);
    fflush(NULL);
    _exit(3);
}
#define NOTHING(name) uint64_t name(void) { return 0; }
#define NEEDS_GAME(name) uint64_t name(void) { needs_game(#name); }
#include "stubs.inc"

int main(int argc, char **argv) {
    setvbuf(stdout,NULL,_IOLBF,BUFSIZ);
    alarm(60);
    puts("PASS  libbbgpu.so and its libraries load, every symbol found");
    bbgpu_register_kernel();
    const BbGpuConfig config={.title="load test",.serial="TEST00000",.user_dir=argc>1 ? argv[1] : ".",.sdk_version=0x5050001,.width=1280,.height=720};
    const int r=bbgpu_init(&config);
    sleep(2); /* its threads start */
    fflush(NULL);
    printf("%s  bbgpu_init: %d, %u PS4 graphics functions registered\n",!r && bbgpu_symbol_count() ? "PASS" : "FAIL",r,bbgpu_symbol_count());
    fflush(NULL);
    _exit(r!=0);
}
