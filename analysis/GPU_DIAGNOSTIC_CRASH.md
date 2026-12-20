# GPU diagnostic crash in `DumpRecentSubmits` (Stage 5)

Date: 2026-12-17, updated 2026-12-20.
- Offline investigation only.
- No library was built, installed or tested.
- The original GPU tree (`~/Projects/octr-android`) and both APKs are unchanged.

Arabic: [GPU_DIAGNOSTIC_CRASH_AR.md](GPU_DIAGNOSTIC_CRASH_AR.md).

## The crash (Test 5, run eu-folder-1, candidate library)
From [eu-folder-1-game.log](../tests/results/2026-12-17-device/eu-folder-1-game.log):
```
Slow prepare: waited 767.4 ms for the GPU to finish frame tick 24538 (this frame: tick 24540)
  draw scheduler 0x79bcaccd78, presenter scheduler 0x79bcadd650
Recent submissions (oldest first):
  1013.8 ms ago: scheduler 0x79bcaccd78 signals 24525, 1 command buffers, waits:
  1011.2 ms ago: scheduler 0x79bcadd650 signals 1, 1 command buffers, waits:Host fault (signal 11) in 0x0 (in no library), address 0x0
  return address libbbgpu.so+0x88df08 (_ZN6Vulkan17DumpRecentSubmitsEv)
```

## 1. Confirmed (from binaries and source)
| # | Fact | How it was verified |
|---|---|---|
| C1 | The candidate's `libbbgpu.so` is exactly the unstripped build in `~/Projects/octr-android-out/gpu-arm` | Same ELF build ID, `7048aec3b3be3ff2504a7360da3f59999d1199d5` |
| C2 | The return address `+0x88df08` is the instruction right after `blr x8` at `+0x88df04`. That call is `vk::Device::getSemaphoreCounterValue` (vulkan-hpp, `vulkan_funcs.hpp:9259`) inside `DumpRecentSubmits`, at `vk_scheduler.cpp:951` | `llvm-addr2line -i` on the unstripped build; disassembly |
| C3 | The call target is `defaultDispatchLoaderDynamic + 0x530`, i.e. the dispatcher's `vkGetSemaphoreCounterValue` entry. It is called only when the recorded wait value is non-zero (`cbz` just before it) | Disassembly; GOT relocation `R_AARCH64_GLOB_DAT defaultDispatchLoaderDynamic` |
| C4 | `Semaphore::Refresh` (`+0x8945c4`) calls the **same** dispatcher entry (`ldr x8,[x24,#0x530]; blr x8`). Refresh runs on GPU waits throughout every session, so that entry was not null | Disassembly. The BB_PERF hooks swap `vkWaitSemaphores(KHR)` and other entries, not this one (`bb_perf_hooks.h`) |
| C5 | The swapchain acquire semaphores are **binary**: `device.createSemaphore({})` with no type chain (`vk_swapchain.cpp:306`) | Source |
| C6 | The presenter adds that semaphore as a wait with the default value 1: `info.AddWait(acquired)` (`vk_presenter.cpp:955`), with `AddWait(vk::Semaphore, u64 tick = 1)` (`vk_scheduler.h:83`). `NoteSubmit` records it, so the dump queries a binary semaphore. This is invalid use in Vulkan: the counter query is defined only for timeline semaphores | Source. `AddWait(acquired)` came with octr-android commit `4a48614` (patch 0013) |
| C7 | The crashing note is the presenter scheduler's (`0x79bcadd650`), the one that waits on the acquire semaphore. The draw scheduler's note before it printed with no waits | Crash log |
| C8 | Both APKs ship the same driver, `libvulkan_freedreno.so` `a71c25d5…`, which identifies itself as **Mesa 26.3.2 (git-959338a325)**. That is the same commit as the local source tree `~/turnip/src/mesa` | sha256; version string in the binary; `git log` |
| C9 | In that Mesa source, Turnip on KGSL (Android) uses `vk_kgsl_sync_type` for binary semaphores. This type has **no `get_value`** (`tu_knl_kgsl.cc:1361`). `vk_common_GetSemaphoreCounterValue` → `vk_sync_get_value` calls `sync->type->get_value(...)` behind only an `assert` (`vk_sync.c:214`) | Source |

**Root cause (confirmed at source level):**
- The diagnostic dump queries the counter of a binary semaphore.
- In this driver's source, that call goes through a null `get_value` pointer.
- A null call made from inside the driver function as a tail call leaves the return address in `DumpRecentSubmits`, which is exactly "in 0x0 … return address … DumpRecentSubmits".

## 2. Strongly suspected, not proven
- **S1. The shipped driver's machine code does what its source says:** `assert` compiled out, a null `get_value` reached by a tail call.
  - The shipped `.so` is stripped (no symbol table) and was built by someone else (its build ID `c91a2db6…` differs from the local build in `~/turnip/out`).
  - The source commit matches, but the code generation was not inspected. If it is not a tail call, the reported return address would point into the driver, not into `libbbgpu`.
- **S2. The original crash is this mechanism.** Everything observed fits: C2–C9, and the presenter's note being the one that crashed. Pending S1, it is the only explanation consistent with C4, which rules out a null dispatcher entry.
- **S3. The folder source is unrelated.**
  - The trigger is any single GPU wait over 200 ms. Run eu-folder-1 was a first EU run, compiling 571 shaders with an empty cache.
  - Patch 0020 does not touch `libbbgpu`.
  - The folder source is correlated by timing, not causal.

## 3. Unverified behaviour in each APK
| | Stable `ctr-test.apk` | Candidate `01813164…`, and export test APK `d8cc4aea…` |
|---|---|---|
| `libbbgpu.so` | `64d3090e…`, build ID `be67e4fe…`, built 2026-12-15 | `65915923…`, build ID `7048aec3…`, built 2026-12-16 in `octr-android-out/gpu-arm` |
| Dump code present | Yes: same strings, and the same machine pattern at `+0x88b644..0x88b658` (`cbz` value → `ldr [disp,#0x530]` → `blr`) | Yes (C2, C3) |
| Same driver | Yes (C8) | Yes (C8) |
| Crash observed | **No.** Never observed, and never tested with a wait over 200 ms | **Once** (Test 5, run eu-folder-1). Not seen in Test 9: 8,428 slow waits, longest 82.9 ms, so the dump never ran |
| Expected behaviour | By the identical code and driver, the same crash at the first dump. **Not reproduced** | The same; reproduction was not attempted on purpose |

The exact source state of the stable build cannot be reconstructed:
- `DumpRecentSubmits` is **not** in octr-android's git history (HEAD `619bf5a` = patch 0018). It lives in that tree's uncommitted changes and in this repo's patch 0019 (committed 2026-12-14; same dump body, including the `if (n.wait_value[i])` query).
- So both builds come from trees carrying patch 0019's dump. The machine-code match above is the evidence used, not a source checkout.

## 4. The proposed fix (isolated, compile-checked only)
- **Patch:** [port/patches/proposed/Graphics-slow-frame-dump-reads-only-timeline-semaphores.patch](../port/patches/proposed/Graphics-slow-frame-dump-reads-only-timeline-semaphores.patch), `1db54a5f…`, against `vk_scheduler.cpp` only.
- `NoteSubmit` also records the submitting scheduler's own work semaphore, which is always a timeline semaphore.
- The dump reads a wait's counter only if that semaphore is a scheduler's own timeline. Any other wait is printed as `[sema … binary or unknown, value not read]`.
- **Nothing is silenced:** every submission and every wait is still printed.
- The real submissions and the presenter's `AddWait(acquired)` are unchanged.
- **Where it lives:** a full copy of the GPU tree at `~/perf-phase/gpu-tree-dumpfix/gpu` (72 MB, `.git` excluded). The patch applies cleanly there with `patch -p1`, giving `vk_scheduler.cpp` `f512855a…`.
- **Check:**
  - The original and the patched file were compiled `-fsyntax-only`, each with its own tree's include paths, using the exact compile command from the `gpu-arm` build. Both passed.
  - The copy's command referenced the original tree 0 times.
- **The original tree was not touched:** its git status hash (`71309297…`) and `vk_scheduler.cpp` hash (`810d9060…`) were the same before and after.
- **Not done (needs explicit approval):** building `libbbgpu.so`, packaging it, installing it, or testing it.

## 5. Regression test (designed, not run)
- Add a diagnostic threshold variable, for example `BB_SLOW_DUMP_MS` (default 200), so the dump runs during ordinary play when set low, such as 25 ms. The presenter's binary waits are then included.
- Without the fix, a crash is expected at the first dump. With the fix: dumps print, `binary or unknown, value not read` appears, and there is no crash.
- This needs a built library and a device session, so it is pending approval.

## 6. Correction to the final audit
- The candidate's `libbbgpu.so` is **not** the stable APK's (see the table in section 3).
- The audit's statement that patch 0020 does not touch `libbbgpu` is still true.
- Which GPU library a release should ship is an open decision.
