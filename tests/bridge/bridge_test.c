/* Tests of the guest CPU bridge (BBA 1.2.0 guest_cpu.h) with x86-64 code of our own: no game files.
 * The same program runs on an x86-64 PC (the guest code runs on the CPU itself, through BBA's
 * runtime_cpu.c: this validates the tests and records the T6 reference) and on ARM64 Android
 * (libbbcpu.so, FEXCore). Every group runs in its own process: a crash or hang fails that group only.
 *
 *   bridge-test [--only T4] [--golden FILE] [--write-golden FILE]
 * FAIL: a requirement of the port is broken. DIFF/INFO/SKIP: for the reader; no effect on the exit code. */
#define _GNU_SOURCE
#include "guest_cpu.h"
#include "guest_syms.h"
#include <errno.h>
#include <math.h>
#include <pthread.h>
#include <setjmp.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/utsname.h>
#include <sys/wait.h>
#include <time.h>
#include <unistd.h>
#ifdef __ANDROID__
#include <malloc.h>
#include <sys/system_properties.h>
#endif

#ifdef GUEST_CPU_NATIVE
#define GUEST_PROT (PROT_READ|PROT_WRITE|PROT_EXEC)
enum { NATIVE=1 };
#else
/* FEXCore only reads guest code: its pages need no host execute permission. */
#define GUEST_PROT (PROT_READ|PROT_WRITE)
enum { NATIVE=0 };
#endif

typedef unsigned long long ull;
extern const unsigned char guest_blob[], guest_blob_end[];
static unsigned char *image;
static int failures;
static const char *golden_path, *write_golden_path;
#define G(symbol) ((uintptr_t)image+SYM_##symbol)
#define CHECK(ok, ...) do { const int ok_=!!(ok); printf("%s  ",ok_ ? "PASS" : "FAIL"); printf(__VA_ARGS__); putchar('\n'); \
                            if (!ok_) ++failures; } while (0)
#define NOTE(kind, ...) do { printf(kind "  "); printf(__VA_ARGS__); putchar('\n'); } while (0)
#define CALL(fn, ...) ({ const uint64_t a_[]={__VA_ARGS__}; guest_cpu_call((fn),sizeof a_/sizeof *a_,a_); })

/* Memory below 64 GiB, as OCTR's runtime_low_map. */
static void *low_map(size_t size, int prot) {
    static _Atomic uintptr_t next=UINT64_C(0x800000000);
    size=(size+65535)&~(size_t)65535;
    for (int i=0;i<4096;++i) {
        const uintptr_t at=atomic_fetch_add(&next,size+65536);
        void *p=mmap((void *)at,size,prot,MAP_PRIVATE|MAP_ANONYMOUS|MAP_FIXED_NOREPLACE,-1,0);
        if (p==(void *)at) return p;
        if (p!=MAP_FAILED) munmap(p,size);
    }
    return NULL;
}
static void *shared_memory(size_t size) {
    void *p=low_map(size,PROT_READ|PROT_WRITE);
    if (!p) { puts("FAIL  no low memory"); fflush(NULL); _exit(1); }
    return p;
}
static void start_thread(pthread_t *thread, void *(*fn)(void *), void *argument) {
    if (pthread_create(thread,NULL,fn,argument)) { puts("FAIL  pthread_create"); fflush(NULL); _exit(1); }
}
static double elapsed_ns(const struct timespec *since) {
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC,&now);
    return (double)(now.tv_sec-since->tv_sec)*1e9+(double)(now.tv_nsec-since->tv_nsec);
}

/* ---- Faults, in the order OCTR will need them ---- */
static _Atomic uintptr_t watch_start, watch_end;
static _Atomic int watch_faults, cpu_faults;
static GuestRegs watch_regs;
static int watch_where;
static __thread sigjmp_buf *volatile recover; /* volatile: the faulting access must not move past the store */
static void on_fault(int sig, siginfo_t *info, void *context) {
    if (guest_cpu_handle_fault(sig,info,context)) { ++cpu_faults; return; }
    const uintptr_t address=(uintptr_t)info->si_addr;
    if (sig==SIGSEGV && address>=watch_start && address<watch_end) {
        if (!watch_faults++) watch_where=guest_cpu_signal_regs(context,&watch_regs);
        const uintptr_t page=(uintptr_t)sysconf(_SC_PAGESIZE);
        mprotect((void *)(address&~(page-1)),page,PROT_READ|PROT_WRITE);
        return;
    }
    if (recover) {
        sigjmp_buf *to=recover;
        recover=NULL;
        siglongjmp(*to,1);
    }
    GuestRegs regs;
    const int where=guest_cpu_signal_regs(context,&regs);
    char line[240];
    const int n=snprintf(line,sizeof line,"FAIL  unexpected signal %d, address %#lx, where=%d, guest offset %#lx, host pc %#lx\n",
                         sig,(unsigned long)address,where,(unsigned long)(regs.rip-(uintptr_t)image),(unsigned long)guest_cpu_host_pc(context));
    if (write(STDOUT_FILENO,line,(size_t)n)<0) _exit(91);
    _exit(90);
}
static void start_guest(void) {
#ifdef __ANDROID__
    mallopt(M_BIONIC_SET_HEAP_TAGGING_LEVEL,M_HEAP_TAGGING_LEVEL_NONE); /* as BBA's probe.c */
#endif
    guest_cpu_init(low_map);
    const size_t size=(size_t)(guest_blob_end-guest_blob);
    image=low_map(size,GUEST_PROT);
    if (!image) { puts("FAIL  no low memory for the guest image"); fflush(NULL); _exit(1); }
    memcpy(image,guest_blob,size);
    guest_cpu_code((uintptr_t)image,(size+65535)&~(size_t)65535);
    struct sigaction action={.sa_sigaction=on_fault,.sa_flags=SA_SIGINFO|SA_NODEFER};
    sigaction(SIGSEGV,&action,NULL); sigaction(SIGBUS,&action,NULL);
    sigaction(SIGILL,&action,NULL); sigaction(SIGTRAP,&action,NULL);
}

/* ---- T0: the device ---- */
static void t0(void) {
    struct utsname u;
    uname(&u);
    NOTE("INFO","kernel %s %s",u.release,u.machine);
#ifdef __ANDROID__
    char model[PROP_VALUE_MAX]="", release[PROP_VALUE_MAX]="", soc[PROP_VALUE_MAX]="";
    __system_property_get("ro.product.model",model);
    __system_property_get("ro.build.version.release",release);
    __system_property_get("ro.soc.model",soc);
    NOTE("INFO","%s, Android %s, SoC %s",model,release,soc);
#endif
    char context[128]="?";
    FILE *attr=fopen("/proc/self/attr/current","r");
    if (attr) { if (fgets(context,sizeof context,attr)) context[strcspn(context,"\n")]=0; fclose(attr); }
    NOTE("INFO","uid %d, SELinux context %s",(int)getuid(),context);
    const long page=sysconf(_SC_PAGESIZE);
    CHECK(page==4096,"page size %ld (condition C4: 4096)",page);
    static const int bits[]={57,52,48,47,42,39,36};
    for (size_t i=0;i<sizeof bits/sizeof *bits;++i) {
        void *at=(void *)((UINT64_C(1)<<bits[i])-65536);
        void *p=mmap(at,4096,PROT_NONE,MAP_PRIVATE|MAP_ANONYMOUS|MAP_FIXED_NOREPLACE,-1,0);
        const int there=p==at || (p==MAP_FAILED && errno==EEXIST);
        if (p!=MAP_FAILED) munmap(p,4096);
        if (there) { NOTE("INFO","%d-bit virtual addresses",bits[i]); break; }
    }
    void *rwx=mmap(NULL,65536,PROT_READ|PROT_WRITE|PROT_EXEC,MAP_PRIVATE|MAP_ANONYMOUS,-1,0);
    CHECK(rwx!=MAP_FAILED,"anonymous RWX memory (the JIT's code buffer)");
    if (rwx!=MAP_FAILED) munmap(rwx,65536);
    void *heap=malloc(64);
    NOTE("INFO","malloc returns %p%s",heap,(uintptr_t)heap>>56 ? " (tagged pointer)" : "");
    free(heap);
    char line[1024];
    int inside=0;
    FILE *f=fopen("/proc/self/maps","r");
    while (f && fgets(line,sizeof line,f)) {
        unsigned long a,b;
        if (sscanf(line,"%lx-%lx",&a,&b)==2 && b>UINT64_C(0x800000000) && a<UINT64_C(0xfc00000000)) {
            line[strcspn(line,"\n")]=0;
            if (inside++<4) NOTE("INFO","already mapped in the guest's range: %.100s",line);
        }
    }
    if (f) fclose(f);
    NOTE("INFO","%d mappings inside [0x800000000, 0xfc00000000) before the guest starts",inside);
    f=fopen("/proc/cpuinfo","r");
    while (f && fgets(line,sizeof line,f)) {
        if (strncmp(line,"Features",8) && strncmp(line,"model name",10)) continue;
        line[strcspn(line,"\n")]=0;
        NOTE("INFO","%s",line);
        break;
    }
    if (f) fclose(f);
}

/* ---- T1 ---- */
static void *recurse(void *unused) {
    (void)unused;
    const size_t size=64u<<20;
    if (!NATIVE) guest_cpu_thread_stack((char *)shared_memory(size)+size-256,size-256);
    const uint64_t depth=400000, r=CALL(G(t1_recurse),depth);
    CHECK(r==depth,"%llu nested guest calls (more than FEXCore's call-return stack holds): %llu",(ull)depth,(ull)r);
    guest_cpu_thread_end();
    return NULL;
}
static void t1(void) {
    CHECK(guest_cpu_call(G(t1_const),0,NULL)==UINT64_C(0x1122334455667788),"no arguments, 64-bit result");
    CHECK(CALL(G(t1_args6),1,2,3,4,5,6)==1+4+9+16+25+36,"6 register arguments");
    if (NATIVE) NOTE("SKIP","8 arguments (BBA's x86 pass-through stops above 6)");
    else CHECK(CALL(G(t1_args8),1,2,3,4,5,6,7,8)==12345678,"8 arguments, two on the stack");
    CHECK(guest_cpu_call(G(t1_align),0,NULL)==8,"stack alignment at entry");
    uint64_t sum=0;
    struct timespec start;
    clock_gettime(CLOCK_MONOTONIC,&start);
    for (int i=0;i<1000000;++i) sum+=CALL(G(t1_args6),(uint64_t)i,0,0,0,0,0);
    const double ns=elapsed_ns(&start);
    CHECK(sum==UINT64_C(499999500000),"1,000,000 calls into the guest");
    NOTE("INFO","host -> guest -> host: %.0f ns per call",ns/1e6);
    pthread_t thread;
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setstacksize(&attr,128u<<20);
    const int before=cpu_faults;
    if (pthread_create(&thread,&attr,recurse,NULL)) { CHECK(0,"pthread_create with a 128 MiB stack"); return; }
    pthread_join(thread,NULL);
    if (!NATIVE) NOTE("INFO","%d faults handled by the guest CPU itself during the recursion",cpu_faults-before);
}

/* ---- T2 ---- */
static int wide_ok;
static double host_wide(uint64_t a, uint64_t b, uint64_t c, uint64_t d, uint64_t e, uint64_t f, uint64_t g, uint64_t h,
                        uint64_t i, uint64_t j, uint64_t k, uint64_t l, uint64_t m, uint64_t n,
                        double p, double q, double r, double s, double t, double u, double v, double w) {
    const uint64_t x[]={a,b,c,d,e,f,g,h,i,j,k,l,m,n};
    const double y[]={p,q,r,s,t,u,v,w};
    wide_ok=1;
    for (unsigned z=0;z<14;++z) if (x[z]!=z+1) { printf("      integer argument %u is %#llx\n",z+1,(ull)x[z]); wide_ok=0; }
    for (unsigned z=0;z<8;++z) if (y[z]!=z+0.5) { printf("      double argument %u is %g\n",z+1,y[z]); wide_ok=0; }
    return 1234.0625;
}
static float host_float(float a, float b) { return a*b+0.125f; }
typedef struct { uint64_t a, b; } Pair;
static Pair host_pair(uint64_t v) { return (Pair){v<<32,v+1}; }
static uint64_t host_nest(uint64_t level) {
    if (!level) return 0;
    return CALL(G(t2_nest),level-1,guest_cpu_host_function((void *)host_nest));
}
static uint64_t host_identity(uint64_t v) { return v^0xff; }
static void t2(void) {
    double d;
    uint64_t r=CALL(G(t2_wide),guest_cpu_host_function((void *)host_wide));
    memcpy(&d,&r,8);
    CHECK(wide_ok && d==1234.0625,"host function with 14 integer and 8 double arguments, double result");
    float f;
    const uint32_t bits=(uint32_t)CALL(G(t2_float),guest_cpu_host_function((void *)host_float));
    memcpy(&f,&bits,4);
    CHECK(f==1.5f*2.25f+0.125f,"host function with float arguments and a float result: %g",(double)f);
    CHECK(CALL(G(t2_pair),guest_cpu_host_function((void *)host_pair))==((UINT64_C(0x1234)<<32)^0x1235),"16-byte structure result in rax:rdx");
    r=CALL(G(t2_nest),6,guest_cpu_host_function((void *)host_nest)); /* levels 6 .. 0 add level + 1 each */
    CHECK(r==7+6+5+4+3+2+1,"7 nested guest/host levels, callee-saved registers intact: %lld",(long long)r);
    const uintptr_t stub=guest_cpu_host_function((void *)host_identity);
    CHECK(stub==guest_cpu_host_function((void *)host_identity),"one stub per host function");
    if (!NATIVE) CHECK(stub<UINT64_C(1)<<40,"the stub is below 1 TiB: %#lx",(unsigned long)stub);
    struct timespec start;
    int ok=1;
    clock_gettime(CLOCK_MONOTONIC,&start);
    for (uint64_t i=0;i<1000000;++i) ok&=CALL(G(t2_callhost),stub,i)==(i^0xff);
    const double ns=elapsed_ns(&start);
    CHECK(ok,"1,000,000 round trips host -> guest -> host function");
    NOTE("INFO","%.0f ns per round trip",ns/1e6);
}

/* ---- T3 ---- */
typedef struct { _Atomic uint64_t published, stop, calls; } PatchState;
static uint64_t stale_seen;
static void *patch_runner(void *state) {
    stale_seen=CALL(G(t3_loop),(uintptr_t)state);
    guest_cpu_thread_end();
    return NULL;
}
static void write_value(uint32_t value, int invalidate) {
    atomic_store((_Atomic uint32_t *)(G(t3_value)+4),value);
    if (invalidate) guest_cpu_invalidate(G(t3_value),16);
}
static uint64_t detour_target(uint64_t v) { return v+1000; }
static void hook_add5(GuestRegs *regs) { regs->gpr[GUEST_RAX]+=5; regs->rip=G(t3_hook_resume); }
static void t3(void) {
    CHECK(guest_cpu_call(G(t3_value),0,NULL)==1,"code before the patch");
    write_value(2,0);
    const uint64_t without=guest_cpu_call(G(t3_value),0,NULL);
    NOTE("INFO","patched without guest_cpu_invalidate: %s",without==2 ? "the new code runs" : "the OLD code still runs, silently");
    guest_cpu_invalidate(G(t3_value),16);
    CHECK(guest_cpu_call(G(t3_value),0,NULL)==2,"patched and invalidated on the same thread");
    PatchState *state=shared_memory(65536);
    write_value(0,1);
    pthread_t thread;
    start_thread(&thread,patch_runner,state);
    while (!state->calls) usleep(100);
    const uint64_t first=state->calls;
    for (uint32_t v=1;v<=3000;++v) {
        write_value(v,1);
        atomic_store(&state->published,v);
        usleep(50);
    }
    usleep(10000);
    const uint64_t calls=state->calls-first;
    atomic_store(&state->stop,1);
    pthread_join(thread,NULL);
    CHECK(!stale_seen && calls>3000,"3000 patches while another thread runs the code: %llu stale results in %llu calls",(ull)stale_seen,(ull)calls);
    /* OCTR's own hook shape, jmp [rip+0] and an address; here to a host function. */
    CHECK(CALL(G(t3_detour),7)==8,"function before the detour");
    unsigned char jump[14]={0xff,0x25};
    const uint64_t target=guest_cpu_host_function((void *)detour_target);
    memcpy(jump+6,&target,8);
    memcpy((void *)G(t3_detour),jump,sizeof jump);
    guest_cpu_invalidate(G(t3_detour),sizeof jump);
    CHECK(CALL(G(t3_detour),7)==1007,"OCTR-style 14-byte jump to a host function, installed after the code ran");
    if (NATIVE) { NOTE("SKIP","guest_cpu_hook (not available on x86-64 hosts)"); return; }
    CHECK(CALL(G(t3_hooked),10)==20,"function before guest_cpu_hook");
    CHECK(guest_cpu_hook(G(t3_hook_site),3,hook_add5) && CALL(G(t3_hooked),10)==25,"guest_cpu_hook edits RAX and RIP");
}

/* ---- T4 ---- */
static unsigned char *pages;
static size_t page_size;
static void protect_pages(void) {
    watch_start=watch_end=0;
    mprotect(pages,4*page_size,PROT_READ|PROT_WRITE);
    memset(pages,0x11,4*page_size);
    mprotect(pages,4*page_size,PROT_READ);
    watch_faults=0;
    watch_where=0;
    memset(&watch_regs,0,sizeof watch_regs);
    watch_start=(uintptr_t)pages;
    watch_end=watch_start+4*page_size;
}
static uint64_t host_store(uint64_t address) { *(volatile uint64_t *)address=77; return 1; }
static uint64_t host_guarded_read(uint64_t address) {
    sigjmp_buf here;
    if (sigsetjmp(here,1)) return 0xbad;
    recover=&here;
    const uint64_t v=*(volatile uint64_t *)address;
    recover=NULL;
    return v;
}
typedef struct { uintptr_t at; uint64_t rounds; } AddArgs;
static void *add_runner(void *p) {
    const AddArgs *a=p;
    for (uint64_t i=0;i<a->rounds;++i) CALL(G(t4_lockadd),a->at,1);
    guest_cpu_thread_end();
    return NULL;
}
static uint64_t load(uintptr_t at) { uint64_t v; memcpy(&v,(void *)at,8); return v; }
static void t4(void) {
    page_size=(size_t)sysconf(_SC_PAGESIZE);
    pages=shared_memory(4*page_size);
    const uintptr_t at=(uintptr_t)pages+64;
    const uint64_t value=UINT64_C(0xfeedface12345678);
    protect_pages();
    uint64_t r=CALL(G(t4_store),at,value);
    CHECK(r==0x5ca1ab1e && load(at)==value && watch_faults==1,
          "guest write to a protected page: unprotected in the handler, then retried (%d faults)",watch_faults);
    CHECK(watch_where==GUEST_CPU_IN_GUEST && watch_regs.rip>=G(t4_store) && watch_regs.rip<G(t4_store_next),
          "RIP at the fault is inside the function: offset %+ld, the write is at %+ld",
          (long)(watch_regs.rip-G(t4_store)),(long)(G(t4_store_site)-G(t4_store)));
    CHECK(watch_regs.gpr[GUEST_RDI]==at && watch_regs.gpr[GUEST_RSI]==value && watch_regs.gpr[GUEST_RBX]==0x5ca1ab1e,"RDI, RSI and RBX at the fault");
    protect_pages();
    const uintptr_t edge=(uintptr_t)pages+page_size-12;
    const uint64_t quad=UINT64_C(0x0102030405060708);
    CALL(G(t4_store_ymm),edge,quad);
    int ok=1;
    for (unsigned i=0;i<4;++i) ok&=load(edge+8*i)==quad;
    CHECK(ok && watch_faults==2 && pages[page_size-13]==0x11 && pages[page_size+20]==0x11,
          "32-byte store across two protected pages (%d faults)",watch_faults);
    protect_pages();
    r=CALL(G(t4_stos),(uintptr_t)pages+100,0x5a,2*page_size);
    ok=!r && pages[99]==0x11 && pages[100+2*page_size]==0x11;
    for (size_t i=0;i<2*page_size;++i) ok&=pages[100+i]==0x5a;
    CHECK(ok && watch_faults==3,"rep stosb across three protected pages (%d faults)",watch_faults);
    protect_pages();
    r=CALL(G(t4_lockadd),at,5);
    CHECK(r==UINT64_C(0x1111111111111111) && load(at)==UINT64_C(0x1111111111111116) && watch_faults==1,"atomic add on a protected page");
    protect_pages();
    r=CALL(G(t2_callhost),guest_cpu_host_function((void *)host_store),at);
    CHECK(r==1 && load(at)==77 && watch_faults==1,"host function called by the guest writes to a protected page");
    if (!NATIVE) CHECK(watch_where==GUEST_CPU_IN_HOST_CALL && watch_regs.rip==G(t2_callhost_ret),
                       "that fault is reported as a host call, with the guest's return address");
    r=CALL(G(t2_callhost),guest_cpu_host_function((void *)host_guarded_read),0x1000);
    CHECK(r==0xbad,"speculative read in a host function recovers with siglongjmp");
    CHECK(CALL(G(t1_args6),1,2,3,4,5,6)==91,"the guest still runs after the recovery");
    /* Unaligned atomics: plain code on x86, a SIGBUS or a slow path on ARM64. */
    watch_start=watch_end=0;
    mprotect(pages,4*page_size,PROT_READ|PROT_WRITE);
    static const unsigned offsets[]={0,1,4,12,60};
    for (size_t i=0;i<sizeof offsets/sizeof *offsets;++i) {
        const uintptr_t a=(uintptr_t)pages+256+offsets[i];
        memset((void *)a,0,8);
        for (int n=0;n<1000;++n) CALL(G(t4_lockadd),a,3);
        CHECK(load(a)==3000,"lock xadd at offset %u of a cache line",offsets[i]);
        memset((void *)a,0,8);
        pthread_t t[2];
        AddArgs args={a,100000};
        for (int n=0;n<2;++n) start_thread(&t[n],add_runner,&args);
        for (int n=0;n<2;++n) pthread_join(t[n],NULL);
        const uint64_t v=load(a);
        if (NATIVE || !offsets[i]) CHECK(v==200000,"... from two threads at once: %llu of 200000",(ull)v);
        else NOTE("INFO","... from two threads at once: %llu of 200000%s",(ull)v,v==200000 ? "" : " (NOT atomic)");
    }
}

/* ---- T5 ---- */
typedef struct { uintptr_t fn, shared; uint64_t n, result; } Job;
static void *job(void *p) {
    Job *j=p;
    j->result=CALL(j->fn,j->shared,j->n);
    guest_cpu_thread_end();
    return NULL;
}
static uint64_t message_passing(uintptr_t writer, uintptr_t reader, uint64_t n) {
    void *shared=shared_memory(65536);
    Job w={writer,(uintptr_t)shared,n,0}, r={reader,(uintptr_t)shared,n,0};
    pthread_t a,b;
    start_thread(&b,job,&r);
    start_thread(&a,job,&w);
    pthread_join(a,NULL);
    pthread_join(b,NULL);
    return r.result;
}
static void *gs_thread(void *out) {
    _Alignas(16) uint64_t block[4];
    uint64_t *tcb=&block[2];
    tcb[0]=tcb[-2]=(uintptr_t)tcb;
    guest_cpu_set_gs(tcb);
    *(uint64_t *)out=CALL(G(t5_gs),(uintptr_t)tcb,2000000);
    guest_cpu_thread_end();
    return NULL;
}
static __thread jmp_buf leave;
static uint64_t host_exit(uint64_t v) { longjmp(leave,(int)v); }
static void *exit_thread(void *out) {
    if (!setjmp(leave)) CALL(G(t2_callhost),guest_cpu_host_function((void *)host_exit),1);
    guest_cpu_abandon();
    *(int *)out=CALL(G(t1_args6),1,2,3,4,5,6)==91;
    guest_cpu_thread_end();
    return NULL;
}
static void t5(void) {
    pthread_t t[8];
    uint64_t wrong[8], bad=0;
    for (int i=0;i<8;++i) { wrong[i]=1; start_thread(&t[i],gs_thread,&wrong[i]); }
    for (int i=0;i<8;++i) { pthread_join(t[i],NULL); bad+=wrong[i]; }
    CHECK(!bad,"8 threads, each with its own GS base: %llu wrong reads",(ull)bad);
    int survived=0;
    start_thread(&t[0],exit_thread,&survived);
    pthread_join(t[0],NULL);
    CHECK(survived,"longjmp out of guest code (pthread_exit), then guest_cpu_abandon");
    const char *tso=getenv("FEX_TSOENABLED");
    const int off=!NATIVE && tso && *tso=='0';
    NOTE("INFO","TSO emulation: %s",NATIVE ? "x86 hardware" : off ? "OFF (FEX_TSOENABLED=0)" : "on");
    const uint64_t n=5000000;
    uint64_t v=message_passing(G(t5_mp_write),G(t5_mp_read),n);
    if (off) NOTE("INFO","message passing, plain moves: %llu violations of x86 order",(ull)v);
    else CHECK(!v,"message passing, plain moves: %llu violations of x86 order",(ull)v);
    v=message_passing(G(t5_mpv_write),G(t5_mpv_read),n);
    if (NATIVE) CHECK(!v,"message passing, SSE moves: %llu violations",(ull)v);
    else NOTE("INFO","message passing, SSE moves: %llu violations (VectorTSOEnabled is off by default)",(ull)v);
    /* The runtime's side: host C reads with acquire what the guest wrote with plain moves. */
    unsigned char *shared=shared_memory(65536);
    Job w={G(t5_mp_write),(uintptr_t)shared,n,0};
    start_thread(&t[0],job,&w);
    v=0;
    for (uint64_t flag=0;flag<n;) {
        flag=atomic_load_explicit((_Atomic uint64_t *)(shared+256),memory_order_acquire);
        v+=atomic_load_explicit((_Atomic uint64_t *)shared,memory_order_acquire)<flag;
    }
    pthread_join(t[0],NULL);
    if (off) NOTE("INFO","guest writes, host reads with acquire: %llu violations",(ull)v);
    else CHECK(!v,"guest writes, host reads with acquire: %llu violations",(ull)v);
    for (int wide=0;wide<2;++wide) {
        uint64_t *counter=shared_memory(65536);
        Job jobs[4];
        for (int i=0;i<4;++i) {
            jobs[i]=(Job){wide ? G(t5_cmpxchg16) : G(t5_lockinc),(uintptr_t)counter,500000,0};
            start_thread(&t[i],job,&jobs[i]);
        }
        for (int i=0;i<4;++i) pthread_join(t[i],NULL);
        CHECK(counter[0]==2000000 && counter[1]==(wide ? 2000000u : 0u),"%s from 4 threads",wide ? "cmpxchg16b" : "lock inc");
    }
}

/* ---- T6 ---- */
typedef struct { uint64_t fn, name; uint32_t kind, flags; } Op;
typedef struct { unsigned char v[32]; uint64_t rax, rdx, flags, pad; } Result;
enum { NORMAL=12, SPECIAL=12, INPUTS=NORMAL+SPECIAL };
static uint32_t rng(void) {
    static uint32_t s=0x9e3779b9;
    s^=s<<13; s^=s>>17; s^=s<<5;
    return s;
}
static void make_inputs(uint32_t in[INPUTS][24]) {
    static const uint32_t special[]={0,0x80000000,0x7f800000,0xff800000,0x7fc00000,0xffc00000,0x7fa00001,0x7fc12345,
                                     0x00000001,0x807fffff,0x7f7fffff,0x3f800000,0xbf800000,0x4f000000,0xcf000000,0x3fc00000};
    for (int i=0;i<INPUTS;++i) for (int k=0;k<24;++k) {
        const uint32_t r=rng();
        float f=0.25f+(float)(r%400000)/1000.0f;
        if (k>=8 && (r>>24&1)) f=-f;
        if (i>=NORMAL) in[i][k]=special[(r>>8)%16];
        else if (k>=16) in[i][k]=r;
        else memcpy(&in[i][k],&f,4);
    }
}
static int near_enough(const Result *a, const Result *b) { /* rcp/rsqrt: each within 1.5 * 2^-12 of the true value */
    for (int i=0;i<8;++i) {
        float x,y;
        memcpy(&x,a->v+4*i,4); memcpy(&y,b->v+4*i,4);
        if (memcmp(&x,&y,4) && !(isnan(x) && isnan(y)) && !(fabsf(x-y)<=fabsf(y)*0.00074f)) return 0;
    }
    return 1;
}
static void print_result(const char *label, const Result *r) {
    printf("      %s ",label);
    for (int i=31;i>=0;--i) printf("%02x%s",r->v[i],i%4 || !i ? "" : "_");
    printf(" rax=%llx rdx=%llx flags=%llx\n",(ull)r->rax,(ull)r->rdx,(ull)r->flags);
}
static void t6(void) {
    static uint32_t in[INPUTS][24];
    make_inputs(in);
    const Op *ops=(const Op *)G(op_table);
    size_t count=0;
    while (ops[count].fn) ++count;
    const size_t total=count*INPUTS;
    Result *results=calloc(total,sizeof *results), *golden=calloc(total,sizeof *golden);
    unsigned char *work=shared_memory(65536);
    for (size_t o=0;o<count;++o) for (size_t i=0;i<INPUTS;++i) {
        Result *r=(Result *)(work+4096);
        memcpy(work,in[i],96);
        memset(r,0,sizeof *r);
        CALL((uintptr_t)image+ops[o].fn,(uintptr_t)work,(uintptr_t)r);
        r->flags&=ops[o].flags;
        results[o*INPUTS+i]=*r;
    }
    /* The reference belongs to this guest image: the image's hash is in its header. */
    uint64_t hash=UINT64_C(0xcbf29ce484222325);
    for (const unsigned char *p=guest_blob;p<guest_blob_end;++p) hash=(hash^*p)*UINT64_C(0x100000001b3);
    const uint64_t header[2]={hash,total};
    if (write_golden_path) {
        FILE *f=fopen(write_golden_path,"wb");
        int ok=f && fwrite(header,sizeof header,1,f)==1 && fwrite(results,sizeof *results,total,f)==total;
        if (f) ok&=!fclose(f);
        CHECK(ok,"reference of %zu instruction tests x %d inputs written",count,INPUTS);
        return;
    }
    uint64_t got[2]={0};
    FILE *f=golden_path ? fopen(golden_path,"rb") : NULL;
    const int loaded=f && fread(got,sizeof got,1,f)==1 && !memcmp(got,header,sizeof got) && fread(golden,sizeof *golden,total,f)==total;
    if (f) fclose(f);
    CHECK(loaded,"reference recorded on a real x86-64 CPU%s",loaded ? "" : " is missing or belongs to another build (--golden)");
    if (!loaded) return;
    size_t exact=0, special_only=0;
    for (size_t o=0;o<count;++o) {
        int normal=0, special=0;
        const char *name=(const char *)image+ops[o].name;
        for (int i=0;i<INPUTS;++i) {
            const Result *a=&results[o*INPUTS+(size_t)i], *b=&golden[o*INPUTS+(size_t)i];
            if (ops[o].kind==1 ? near_enough(a,b) : !memcmp(a,b,sizeof *a)) continue;
            if (!normal && !special) {
                printf("%s  %s, %s input %d\n",i<NORMAL ? "FAIL" : "DIFF",name,i<NORMAL ? "ordinary" : "special (NaN/inf/denormal)",i);
                print_result("got ",a);
                print_result("want",b);
            }
            if (i<NORMAL) ++normal; else ++special;
        }
        if (normal) ++failures; else ++exact;
        if (!normal && special) ++special_only;
    }
    printf("%s  %zu of %zu instruction tests match x86 on ordinary values; %zu of them differ on special values only\n",
           exact==count ? "PASS" : "FAIL",exact,count,special_only);
}

/* ---- T7: floating point calls into the guest without changing the bridge ---- */
typedef struct { uint64_t fn, gpr[6]; unsigned char xmm[8][16]; uint64_t rax, pad; unsigned char xmm0[16]; } FpCall;
_Static_assert(offsetof(FpCall,xmm)==56 && offsetof(FpCall,rax)==184 && offsetof(FpCall,xmm0)==200,"fp_thunk in guest.s");
static void t7(void) {
    float stored=0, f;
    FpCall c={.fn=G(t7_mix),.gpr={(uintptr_t)&stored,3}};
    const float args[5]={10.5f,2.25f,-1.5f,9,4};
    for (int i=0;i<5;++i) memcpy(c.xmm[i],&args[i],4);
    CALL(G(fp_thunk),(uintptr_t)&c);
    memcpy(&f,c.xmm0,4);
    const float want=(10.5f-2.25f)*-1.5f+9.0f/4+3;
    CHECK(f==want && stored==want,"float f(void *, int, 5 floats) through a guest thunk: %g",(double)f);
    FpCall d={.fn=G(t7_sum8)};
    const double v[8]={1,2,3,4,5,6,7,8};
    for (int i=0;i<8;++i) memcpy(d.xmm[i],&v[i],8);
    CALL(G(fp_thunk),(uintptr_t)&d);
    double r;
    memcpy(&r,d.xmm0,8);
    CHECK(r==(1+2)*(3+4)-(5+6)*(7+8.0),"double f(8 doubles) through a guest thunk: %g",r);
}

int main(int argc, char **argv) {
    static const struct { const char *name, *title; void (*run)(void); int guest; } groups[]={
        {"T0","the device",t0,0}, {"T1","calls into the guest",t1,1}, {"T2","calls of host functions",t2,1},
        {"T3","code patched while it runs",t3,1}, {"T4","faults and unaligned atomics",t4,1},
        {"T5","threads, TLS and memory order",t5,1}, {"T6","instructions against a real x86 CPU",t6,1},
        {"T7","floating point calls",t7,1}};
    const char *only=NULL;
    for (int i=1;i<argc;++i) {
        if (!strcmp(argv[i],"--only") && i+1<argc) only=argv[++i];
        else if (!strcmp(argv[i],"--golden") && i+1<argc) golden_path=argv[++i];
        else if (!strcmp(argv[i],"--write-golden") && i+1<argc) { write_golden_path=argv[++i]; only="T6"; }
        else { fprintf(stderr,"usage: bridge-test [--only T4] [--golden FILE] [--write-golden FILE]\n"); return 2; }
    }
    setvbuf(stdout,NULL,_IOLBF,BUFSIZ);
    int bad=0, ran=0;
    for (size_t i=0;i<sizeof groups/sizeof *groups;++i) {
        if (only && strcmp(only,groups[i].name)) continue;
        ++ran;
        printf("== %s: %s\n",groups[i].name,groups[i].title);
        fflush(stdout);
        const pid_t child=fork();
        if (child<0) { perror("fork"); return 2; }
        if (!child) {
            alarm(180);
            if (groups[i].guest) start_guest();
            groups[i].run();
            fflush(NULL);
            _exit(failures ? 1 : 0);
        }
        int status=0;
        waitpid(child,&status,0);
        if (WIFSIGNALED(status)) printf("FAIL  %s ended by signal %d%s\n",groups[i].name,WTERMSIG(status),WTERMSIG(status)==SIGALRM ? " (time limit)" : "");
        else if (WEXITSTATUS(status)>1) printf("FAIL  %s stopped with exit code %d\n",groups[i].name,WEXITSTATUS(status));
        bad+=status!=0;
    }
    if (!ran) { fprintf(stderr,"no such group: %s\n",only); return 2; }
    printf("== %s: %d of %d groups passed\n",bad ? "FAILED" : "OK",ran-bad,ran);
    return bad!=0;
}
