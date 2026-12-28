// Tests bbport_image_recheck.h: a change of a picture's memory after its upload is found, and nothing else is.
#include "bbport_image_recheck.h"
#include <chrono>
#include <cstdio>
#include <cstring>
#include <random>
#include <sys/mman.h>
using namespace BbImageRecheck;
static int bad, good;
static void Ok(bool c, const char* what) { c ? ++good : ++bad; if (!c) std::printf("FAILED: %s\n", what); }
struct World {
    Recheck r; std::vector<u64> missed; bool ready = true;
    void Run(u64 ms) { r.Run(ms, [&](u64, u64, u64) { return ready; }, [&](u64 id, u64, u64, u64) { missed.push_back(id); }); }
    void To(u64 from, u64 to) { for (u64 t = from; t <= to; t += 16) Run(t); }
};
int main() {
    constexpr std::size_t Size = 512 << 10;
    auto* p = static_cast<unsigned char*>(mmap(nullptr, Size, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0));
    const u64 a = u64(p); std::mt19937 rng(7);
    auto fill = [&] { for (std::size_t i = 0; i < Size; i += 4) { u32 v = rng(); std::memcpy(p + i, &v, 4); } };
    fill();
    { World w; w.r.Note(1, a, Size, 1000); w.To(1000, 9000); Ok(w.missed.empty(), "unchanged: silent"); Ok(w.r.stats.looks == 4, "four looks"); Ok(w.r.Count() == 0, "then forgotten"); }
    for (u64 at : {0ull, 300ull, 1500ull, 5000ull}) { World w; w.r.Note(1, a, Size, 1000); w.To(1000, 1000 + at); fill(); w.To(1016 + at, 9000);
        Ok(w.missed == std::vector<u64>{1}, "loaded after the upload: found once"); Ok(w.r.Count() == 0, "found: forgotten until the next upload"); }
    { World w; std::memset(p, 0xa8, Size); fill(); std::memset(p + Size / 8, 0xa8, Size - Size / 8); w.r.Note(1, a, Size, 1000); fill(); w.To(1000, 1200); Ok(w.missed.size() == 1, "half loaded as in the lobby: found within 200 ms"); }
    { int found = 0; for (int i = 0; i < 100; ++i) { World w; w.r.Note(1, a, Size, 1000); const std::size_t at = rng() % (Size - 4096); p[at] ^= 1; for (int k = 0; k < 4096; ++k) p[at + k] ^= 0x55; w.To(1000, 1200); found += w.missed.size() == 1; } Ok(found == 100, "any changed 4 KiB is found"); }
    { World w; w.r.Note(1, a, Size, 1000); fill(); w.ready = false; w.To(1000, 9000); Ok(w.missed.empty(), "noticed already: left alone"); }
    { World w; w.r.Note(1, a, Size, 1000); fill(); w.r.Forget(1); w.To(1000, 9000); Ok(w.missed.empty(), "forgotten: left alone"); }
    { World w; w.r.Note(1, a, Size, 1000); fill(); w.r.Note(1, a, Size, 1016); w.To(1016, 9000); Ok(w.missed.empty(), "uploaded again: the new contents count"); }
    { World w; for (u64 t = 1000; t < 5000; t += 33) { fill(); w.r.Note(1, a, Size, t); w.Run(t); } Ok(w.missed.empty() && w.r.stats.busy > 50, "a video: passed over"); }
    { World w; w.r.Note(1, a, Size, 1000); mprotect(p, Size, PROT_NONE); w.To(1000, 9000); mprotect(p, Size, PROT_READ | PROT_WRITE); Ok(w.missed.empty() && w.r.stats.unreadable == 1, "closed to reads: no fault"); }
    { World w; auto* q = mmap(nullptr, Size, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0); w.r.Note(1, u64(q), Size, 1000); munmap(q, Size); w.To(1000, 9000); Ok(w.missed.empty() && w.r.stats.unreadable == 1, "memory gone: no fault"); }
    for (std::size_t s : {8, 63, 64, 65, 100, 1024, 4097}) { World w; w.r.Note(1, a, s, 1000); w.To(1000, 9000); Ok(w.missed.empty(), "small sizes"); }
    { World w; for (u64 i = 0; i < 400; ++i) w.r.Note(i + 1, a, Size, 1000); Ok(w.r.stats.noted == 400, "a burst: all noted"); fill(); w.To(1000, 9000); Ok(w.missed.size() == 400, "a burst: all found"); }
    using C = std::chrono::steady_clock; u64 h; const auto t0 = C::now(); for (int i = 0; i < 2000; ++i) Sample(a, Size, 512, h);
    std::printf("%d passed, %d failed; one look at 512 KiB: %.1f us\n", good, bad, std::chrono::duration<double, std::micro>(C::now() - t0).count() / 2000);
    return bad != 0;
}
