// Regression test for the slow-frame dump (DumpRecentSubmits) of vk_scheduler.cpp.
// run.sh cuts SubmitNote, NoteSubmit and DumpRecentSubmits out of a vk_scheduler.cpp, verbatim,
// into extracted.inc; this file compiles them against the same vulkan-hpp headers and settings
// as the real build (dynamic dispatcher, no exceptions, no constructors), with a fake
// vkGetSemaphoreCounterValue modelled on Mesa/Turnip on KGSL:
//   vk_common_GetSemaphoreCounterValue -> vk_sync_get_value -> sync->type->get_value(...)
// where the binary sync type (vk_kgsl_sync_type) has no get_value (a null pointer) and the
// timeline type has one.
// PATCHED: the file under test has the fix (NoteSubmit takes the scheduler's own timeline).
// Mode "count" (default): a null get_value is counted, not called. Mode "real": it is called,
// in a child process, as the driver would; the parent reports how the child ended.
#define VULKAN_HPP_DISPATCH_LOADER_DYNAMIC 1
#define VULKAN_HPP_NO_CONSTRUCTORS
#define VULKAN_HPP_NO_EXCEPTIONS
#include <vulkan/vulkan.hpp>
VULKAN_HPP_DEFAULT_DISPATCH_LOADER_DYNAMIC_STORAGE

#include <algorithm>
#include <array>
#include <chrono>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <map>
#include <mutex>
#include <string>
#include <sys/wait.h>
#include <unistd.h>
#include <vector>

using u32 = std::uint32_t;
using u64 = std::uint64_t;

namespace Vulkan {
struct Instance { // only for SegmentTimer::Init, which this test never calls
    vk::Device GetDevice() const { return {}; }
    u32 GetGraphicsQueueFamilyIndex() const { return 0; }
    vk::PhysicalDevice GetPhysicalDevice() const { return {}; }
};
#include "extracted.inc"
} // namespace Vulkan

// ---- the fake driver ----
struct FakeSync { u64 value; };
using GetValueFn = VkResult (*)(FakeSync*, uint64_t*);
static VkResult TimelineGetValue(FakeSync* s, uint64_t* v) { *v = s->value; return VK_SUCCESS; }
struct FakeSyncType { const char* name; GetValueFn get_value; };
static FakeSyncType kgsl_binary{"binary (vk_kgsl_sync_type)", nullptr};
static FakeSyncType timeline_type{"timeline", TimelineGetValue};
static std::map<u64, std::pair<FakeSync, FakeSyncType*>> sems;
static std::vector<u64> queried;
static int null_calls = 0;
static bool real_null = false;

static VKAPI_ATTR VkResult VKAPI_CALL FakeGetSemaphoreCounterValue(VkDevice, VkSemaphore s, uint64_t* v) {
    const u64 h = u64(s);
    queried.push_back(h);
    auto it = sems.find(h);
    if (it == sems.end()) return VK_ERROR_UNKNOWN;
    GetValueFn f = it->second.second->get_value;
    if (!f) {
        ++null_calls;
        if (!real_null) return VK_ERROR_UNKNOWN;
    }
    return f(&it->second.first, v); // real mode: a call through a null pointer, as in Mesa
}

#ifdef PATCHED
#define NOTE(sched, si, ti, own) Vulkan::NoteSubmit(sched, dev, si, ti, vk::Semaphore(VkSemaphore(own)))
#else
#define NOTE(sched, si, ti, own) Vulkan::NoteSubmit(sched, dev, si, ti)
#endif

static int checks = 0, failures = 0;
static void Check(bool ok, const std::string& what) {
    ++checks;
    if (!ok) ++failures;
    std::fprintf(stderr, "  %s %s\n", ok ? "PASS" : "FAIL", what.c_str());
}

int main(int argc, char** argv) {
    real_null = argc > 1 && !std::strcmp(argv[1], "real");
    VULKAN_HPP_DEFAULT_DISPATCHER.vkGetSemaphoreCounterValue = FakeGetSemaphoreCounterValue;
    const vk::Device dev{reinterpret_cast<VkDevice>(u64(0x10))};

    // Semaphores. Scheduler work semaphores are timelines; the swapchain's are binary.
    const u64 TD = 0x1001, TP = 0x2002, TF = 0x4004; // draw, presenter, flip schedulers
    const u64 B1 = 0x3003, B2 = 0x3005;               // swapchain acquire (binary)
    const u64 TX = 0x5005;                            // a timeline no noted scheduler owns
    sems[TD] = {{24524}, &timeline_type};
    sems[TP] = {{0}, &timeline_type};
    sems[TF] = {{6}, &timeline_type};
    sems[TX] = {{2}, &timeline_type};
    sems[B1] = {{0}, &kgsl_binary};
    sems[B2] = {{0}, &kgsl_binary};

    auto submit = [&](const void* sched, u64 own, std::vector<u64> waits, std::vector<u64> values, u64 signal) {
        std::vector<vk::Semaphore> w;
        for (u64 h : waits) w.push_back(vk::Semaphore(VkSemaphore(h)));
        const vk::Semaphore sig = vk::Semaphore(VkSemaphore(own));
        const vk::TimelineSemaphoreSubmitInfo ti{
            .waitSemaphoreValueCount = u32(values.size()), .pWaitSemaphoreValues = values.data(),
            .signalSemaphoreValueCount = 1, .pSignalSemaphoreValues = &signal};
        const vk::SubmitInfo si{.waitSemaphoreCount = u32(w.size()), .pWaitSemaphores = w.data(),
                                .commandBufferCount = 1, .signalSemaphoreCount = 1, .pSignalSemaphores = &sig};
        NOTE(sched, si, ti, own);
    };
    const void* D = reinterpret_cast<const void*>(u64(0xd000));
    const void* P = reinterpret_cast<const void*>(u64(0xe000));
    const void* F = reinterpret_cast<const void*>(u64(0xf000));
    // The crash's pattern: the draw scheduler's submission, then the presenter's, which waits on
    // the swapchain's acquire semaphore (value 1, the AddWait default) and on the frame.
    submit(D, TD, {}, {}, 24525);
    submit(F, TF, {TD, TP}, {24525, 0}, 7);   // a timeline wait with value 0 is not read (as before)
    submit(P, TP, {B1, TD}, {1, 24525}, 1);
    submit(P, TP, {B2, TX}, {1, 3}, 2);       // binary again, and a timeline of no noted scheduler
    const int total_waits = 0 + 2 + 2 + 2, total_submits = 4;

    if (real_null) {
        std::fflush(nullptr);
        const pid_t pid = fork();
        if (pid == 0) {
            freopen("/dev/null", "w", stdout);
            Vulkan::DumpRecentSubmits();
            _exit(0);
        }
        int st = 0;
        waitpid(pid, &st, 0);
        if (WIFSIGNALED(st)) {
            std::printf("child ended by signal %d (%s)\n", WTERMSIG(st), strsignal(WTERMSIG(st)));
            return 2;
        }
        std::printf("child exited normally, code %d\n", WEXITSTATUS(st));
        return WEXITSTATUS(st);
    }

    // Capture the dump's output.
    char path[] = "/tmp/dumptestXXXXXX";
    const int fd = mkstemp(path);
    std::fflush(stdout);
    const int saved = dup(1);
    dup2(fd, 1);
    Vulkan::DumpRecentSubmits();
    std::fflush(stdout);
    dup2(saved, 1);
    close(saved);
    std::string out;
    {
        FILE* f = std::fopen(path, "r");
        char buf[4096];
        size_t n;
        while ((n = std::fread(buf, 1, sizeof buf, f)) > 0) out.append(buf, n);
        std::fclose(f);
        unlink(path);
    }
    std::printf("%s", out.c_str());

    auto count = [&](const std::string& s) {
        size_t c = 0;
        for (size_t p = out.find(s); p != std::string::npos; p = out.find(s, p + 1)) ++c;
        return c;
    };
    auto was_queried = [&](u64 h) { return std::count(queried.begin(), queried.end(), h); };

    std::fprintf(stderr, "checks:\n");
    Check(was_queried(TD) == 2, "timeline waits are read: the draw timeline (value 24525) read for both waits on it, got " +
                                std::to_string(was_queried(TD)));
    Check(out.find("[sema 1001 value 24525, now 24524]") != std::string::npos,
          "a timeline wait prints its value and the counter now (24525, now 24524)");
    Check(was_queried(TP) == 0, "a timeline wait with value 0 is not read (unchanged behaviour)");
    Check(was_queried(B1) == 0 && was_queried(B2) == 0, "binary waits (swapchain acquire) are not read: " +
                                                       std::to_string(was_queried(B1) + was_queried(B2)) + " queries");
    Check(null_calls == 0, "no null get_value reached in the driver model: " + std::to_string(null_calls));
    Check(out.find("[sema 3003 binary or unknown, value not read]") != std::string::npos &&
              out.find("[sema 3005 binary or unknown, value not read]") != std::string::npos,
          "binary waits are still printed, with their handle");
    Check(count("[sema ") == size_t(total_waits), "every wait is printed: " + std::to_string(count("[sema ")) + " of " +
                                                  std::to_string(total_waits));
    Check(count(" ms ago: scheduler ") == size_t(total_submits),
          "every submission is printed: " + std::to_string(count(" ms ago: scheduler ")) + " of " +
              std::to_string(total_submits));
    Check(out.find("signals 24525, 1 command buffers") != std::string::npos,
          "submission details (signal value, command buffers) still printed");
    for (u64 h : queried) {
        const bool owned = h == TD || h == TP || h == TF;
        if (!owned) Check(false, "a query on a semaphore no noted scheduler owns: " + std::to_string(h));
    }
    std::fprintf(stderr, "%d checks, %d failed\n", checks, failures);
    return failures ? 1 : 0;
}
