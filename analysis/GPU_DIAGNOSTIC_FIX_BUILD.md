# GPU diagnostic fix: build and offline verification (2026-12-20)

**Status:**
- A separate test APK with the corrected `libbbgpu.so` is built and verified offline.
- **It is not installed. The game was not launched, and no device test was run.** Installation waits for explicit approval.
- Nothing was committed.

Background: [GPU_DIAGNOSTIC_CRASH.md](GPU_DIAGNOSTIC_CRASH.md). Arabic: [GPU_DIAGNOSTIC_FIX_BUILD_AR.md](GPU_DIAGNOSTIC_FIX_BUILD_AR.md).

## Results at a glance
| Item | Value |
|---|---|
| Test APK | `~/perf-phase/apk-gpu-dumpfix/ctr-gpu-dumpfix.apk`, **SHA-256 `c9946f037efc7d720468b084645996149bf77f6bab81b20fd9a0233bcb8789d7`**, 7,803,338 bytes |
| Corrected `libbbgpu.so` (packaged: stripped, username scrubbed) | **`8dca28ec9fbf46c1354418831ba4d4d61b7b2bb37062ec4829f71dd68f5ce47b`**, 11,110,360 bytes, build ID `673f16587172d504781c27c2602e007be0b4ee08` |
| Corrected `libbbgpu.so` (unstripped, for symbolizing) | `~/perf-phase/libbbgpu-dumpfix-unstripped.so`, `9741abd03dbabc895058ba3605acfab6fdef7c942d96971e6c0f56bebc110c72` |
| Package / version | `dev.ctrnf.testapp`, versionCode 8, versionName 0.8.3-beta (unchanged) |
| Signing | APK Signature Scheme v3, signer `CN=CTR NF Android Port` `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`. Lineage from `CN=Android Debug` `3ef42dd6…`. All identical to the candidate and the export APK |
| Base | The installed export test APK `d8cc4aea…`. Only `lib/arm64-v8a/libbbgpu.so` differs; every other entry is byte-identical |
| Regression test | `tests/gpu-dump/run.sh`: **PASS**. The patched code passes 9 of 9 checks; the original, as a control, fails 6 checks and crashes with SIGSEGV |
| Untouched | Frozen candidate `01813164…`, export APK `d8cc4aea…`, original GPU tree (git status hash `71309297…`, `vk_scheduler.cpp` `810d9060…`, HEAD `619bf5a`), the installed app |

## 1. Exact source diff
One file, `gpu/shadps4/video_core/renderer_vulkan/vk_scheduler.cpp`.
- Original: `810d90606701fa7f3d9f0cd6672dbafd3eb16f9e2a70b3df313b9e43ea61cb1e`.
- Patched: `f512855af9e9d9be81754ebce9a0e8e99a831302b1c83a19c4c667e476192370`.
- Patch file: [port/patches/proposed/Graphics-slow-frame-dump-reads-only-timeline-semaphores.patch](../port/patches/proposed/Graphics-slow-frame-dump-reads-only-timeline-semaphores.patch), `1db54a5f…`.

```diff
@@ -859,6 +859,7 @@
 struct SubmitNote {
     const void* scheduler;
+    u64 own_timeline; ///< the submitting scheduler's own (timeline) work semaphore
     u64 signal;
@@ -916,11 +917,13 @@
 void NoteSubmit(const void* scheduler, vk::Device device, const vk::SubmitInfo& si,
-                const vk::TimelineSemaphoreSubmitInfo& ti, u32 ts_base = ~0u) {
+                const vk::TimelineSemaphoreSubmitInfo& ti, vk::Semaphore own_timeline,
+                u32 ts_base = ~0u) {
     ...
     n.scheduler = scheduler;
+    n.own_timeline = u64(VkSemaphore(own_timeline));
@@ -947,6 +950,19 @@  (DumpRecentSubmits, per wait)
             u64 current = ~0ull;
+            // Only a scheduler's own work semaphore is known to be a timeline semaphore. ...
+            bool timeline = false;
+            for (const SubmitNote& m : submit_notes) {
+                timeline |= m.scheduler && m.own_timeline == n.wait_sema[i];
+            }
+            if (!timeline) {
+                std::printf(" [sema %llx binary or unknown, value not read]",
+                            (unsigned long long)n.wait_sema[i]);
+                continue;
+            }
             if (n.wait_value[i]) {
                 const auto [r, v] = submit_notes_device.getSemaphoreCounterValue(...);
@@ -1142,7 +1158,7 @@
-    NoteSubmit(this, instance.GetDevice(), submit_info, timeline_si);
+    NoteSubmit(this, instance.GetDevice(), submit_info, timeline_si, work_semaphore.Handle());
@@ -1249,7 +1265,7 @@
-            NoteSubmit(this, instance.GetDevice(), submit_info, timeline_si, ts_base);
+            NoteSubmit(this, instance.GetDevice(), submit_info, timeline_si, work_semaphore.Handle(), ts_base);
```
- The real `vkQueueSubmit` calls, the presenter's waits and `Semaphore::Refresh` are not changed.
- Every submission and every wait is still printed. A binary (or unrecognised) wait is printed with its handle but without a counter value.

## 2. Build
**Source tree.**
- `~/perf-phase/gpu-tree-dumpfix` is a copy of the whole `octr-android` checkout, without `.git`. The build reads `../tests`, `../dlss_bridge` and other sibling folders, so the whole checkout was needed.
- Before patching, `diff -rq` found it identical to the original.
- After patching, exactly one file differs.

**Configuration.** It was taken from the candidate build's `CMakeCache.txt` (`~/Projects/octr-android-out/gpu-arm`, the build whose `libbbgpu.so` has the candidate's build ID `7048aec3…`):
```
cmake -S ~/perf-phase/gpu-tree-dumpfix/gpu -B ~/perf-phase/gpu-arm-dumpfix -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE=~/Android/Sdk/ndk/29.0.14206865/build/cmake/android.toolchain.cmake \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-30 -DANDROID_STL=c++_shared \
  -DCMAKE_BUILD_TYPE=RelWithDebInfo -DBB_PGO=off -DBB_LTO=OFF -DBB_NET=OFF \
  -DCMAKE_FIND_ROOT_PATH=<gpu-deps>/prefix;<gpu-deps>/host/usr -DCMAKE_PREFIX_PATH=(same) \
  -DCMAKE_FIND_ROOT_PATH_MODE_PACKAGE=BOTH -DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=BOTH \
  -DGLSLANG_COMPILER=<gpu-deps>/host/usr/bin/glslangValidator \
  -Dtsl-robin-map_DIR=... -DVulkanMemoryAllocator_DIR=... -DBoost_NO_BOOST_CMAKE=ON -DBoost_INCLUDE_DIR=<gpu-deps>/src/boost \
  "-DCMAKE_C_FLAGS=-ffile-prefix-map=<copy>=<original checkout> -ffile-prefix-map=<new build>=<candidate build>" (same for CXX)
ninja -C ~/perf-phase/gpu-arm-dumpfix -j 6 bbgpu
```
- **The one addition is `-ffile-prefix-map`.** It only rewrites the copy's paths to the original paths in file names and debug information, so that the outputs can be compared.
- After normalising paths, the compile and link commands are identical to the candidate's for all 260 build steps.

**Proof the configuration is exact (unpatched build from the copy first):**
- The build ID differs (`14385104…`), because of the embedded build date and time.
- A comparison of all 11,286 functions, by normalised disassembly, found **0 code differences**.
- Section sizes are identical.
- The only differing strings are `__DATE__`/`__TIME__` (Dec 14/16 against Dec 20).

**Patched build:**
- The incremental rebuild compiled only `vk_scheduler.cpp`, then linked (2 steps, 5 s).
- The packaging steps are the same as `port/app/build.sh` lines 39 and 43: `llvm-strip`, then replacing `/home/<user>/` with `/home/bbbbb/`.
- Applied to the candidate's unstripped build, these two steps give **exactly** the candidate APK's library `65915923…`, so the packaging is faithful too.

Logs: `~/perf-phase/gpu-arm-dumpfix-configure.log`, `-build-unpatched.log`, `-build-patched.log`.

## 3. Binary verification
| Check | Candidate lib | Corrected lib |
|---|---|---|
| Format | ELF64, AArch64, shared object | same |
| Needed libraries | libnativewindow, libm, libc++_shared, libdl, libc (soname libbbgpu.so) | same |
| Load segments / GNU_STACK | 1 R, 1 RX, 2 RW, all 0x4000-aligned; stack non-executable | same |
| Dynamic symbols | 7,294 defined, 445 imported | **identical set** (names and types) |
| `.symtab` / debug sections | stripped | stripped |
| Username in strings | none | none |
| New message string | absent | present once |

**Where the machine code differs, patched against the unpatched copy build (full report: [gpu-dumpfix-binary-comparison.txt](../tests/results/2026-12-17-device/gpu-dumpfix-binary-comparison.txt)):**
- **The three intended functions:**
  - `DumpRecentSubmits` (199 → 210 instructions);
  - `Scheduler::SubmitExecution` (493 → 494) and the `SubmitAsync` lambda (602 → 603). `NoteSubmit` is inlined into both, and each stores the new field.
- **40 other functions:** the only change is the low-12-bit page offset of a data address (`ldr xN, [xN]` ↔ `ldr xN, [xN, #off]`, and the PLT stubs). `.data` grew by 0xC0 bytes (24 notes × 8 bytes), which moved the data after it. Plus one alignment pad (`udf`) after `__umodti3`. **No instruction other than these offsets changed.**
- **`Semaphore::Refresh`** (the timeline read used on every GPU wait): **unchanged**.
- `.text` grew by 0x30 bytes and `.data` by 0xC0. All other loadable sections are the same size.

## 4. Regression tests
**`tests/gpu-dump/run.sh`, with `harness.cpp` (new), runs on the PC.**
- It cuts `SubmitNote`, `NoteSubmit` and `DumpRecentSubmits` **verbatim** out of a `vk_scheduler.cpp`.
- It compiles them with g++ (C++23, `-DNDEBUG` as in the real build) against the **same vulkan-hpp headers** (`gpu-deps/prefix/include`) and the same settings (dynamic dispatcher, no exceptions, no constructors).
- It installs a fake `vkGetSemaphoreCounterValue` modelled on Mesa/Turnip on KGSL: binary semaphores' sync type has a **null `get_value`**; timeline semaphores have one.
- The scenario replays the crash's pattern:
  - a draw scheduler submission;
  - a flip submission waiting on the draw timeline, plus a timeline wait with value 0;
  - presenter submissions waiting on the swapchain acquire semaphore (binary, value 1), on the draw timeline, and on a timeline no noted scheduler owns.
- Output: [gpu-dump-regression.txt](../tests/results/2026-12-17-device/gpu-dump-regression.txt).

| Required check | Patched `f512855a…` | Original `810d9060…` (control) |
|---|---|---|
| Timeline waits query their counter normally | PASS: draw timeline read for both waits on it; prints `[sema 1001 value 24525, now 24524]` | reads them too |
| A timeline wait with value 0 is not read (unchanged) | PASS | same |
| Binary waits logged without querying their counter | PASS: 0 queries; printed as `[sema 3003 binary or unknown, value not read]` | **FAIL**: 2 queries on binary semaphores |
| All wait information still in the output | PASS: 6 of 6 waits and 4 of 4 submissions printed, with signal values and command buffer counts | printed |
| No null function pointer invoked | PASS: 0 null `get_value` calls. In "real" mode (the null pointer is actually called, in a child process) the child exits normally | **FAIL**: 2 null calls; in real mode the child **dies of SIGSEGV**, as on the phone |
| Normal semaphore refresh unchanged | PASS: `Semaphore::Refresh` is not in the changed code, and its machine code is identical (section 3) | n/a |

**Overall: PASS.** The control proves the test detects the bug.

## 5. Remaining risks
1. **The driver model is a model.** It follows the Mesa 26.3.2 source, the same commit as the shipped driver. It is not the shipped binary, which has no symbols.
2. **Fewer counter values in the dump.** A timeline wait on a semaphore whose scheduler has no note in the 24-entry ring is now printed without its counter (`binary or unknown`) instead of being read.
   - In this code every timeline wait is a scheduler work semaphore, so this only happens if that scheduler's notes have rotated out.
   - It is diagnostic detail only.
3. **Cost.** The ownership check scans the 24 notes per wait. It runs only inside the dump, at most 3 times per run, never on the frame path. The only per-submission cost is one extra 8-byte store.
4. **The real Vulkan path is untested.** It cannot be tested offline. Nothing has run on the Adreno 750 yet.
5. **The base matters.** The APK is built on the installed export test APK, so it also contains the save-export UI, not the frozen candidate's Java code. It differs from what is installed only in the GPU library.

## 6. Required device tests (pending; each needs explicit approval)
1. **Install as an update** (`adb install -r`, no uninstall, no clear data). Confirm the signer, versionCode 8, saves intact, and `game_source=folder`.
2. **Forced-dump regression (pending, the main one).**
   - Make the dump run during play.
   - This needs either a diagnostic threshold variable (not in this build; it would need a further small patch and rebuild) or a naturally slow frame over 200 ms, such as a first run with an empty shader cache.
   - Expected: `Recent submissions` printed with `binary or unknown, value not read` for the presenter's acquire wait, and no `Host fault`.
3. **Normal session check:** a short race under the 52 °C protocol. Expected: FPS and frame times equal to the candidate's, no crash, no device lost.
4. **Rollback check:** `install -r` of the export APK `d8cc4aea…` (same signer) restores the previous library.

The test APK is at `~/perf-phase/apk-gpu-dumpfix/ctr-gpu-dumpfix.apk` (copy in the session scratchpad). **It stays uninstalled until approved.**
