# CTR Nitro-Fueled Android — Phase A: Feasibility Report

Date: 2026-12-11 · Phase: A (Reverse Engineering & Feasibility) · Status: **complete, with blockers for Phase B+**

---

## ملخص تنفيذي (Arabic summary)

**الخلاصة: المشروع ممكن تقنياً، لكنه ليس "نقلاً مباشراً".** نسخة الكمبيوتر (OCTR) لا تحتوي على كود مصدري للعبة. هي تشغّل ملف اللعبة الأصلي من نسخة PS4 (`eboot.bin`، بمعمارية x86-64) مباشرة على معالج الكمبيوتر، مع طبقة صغيرة تحل محل مكتبات نظام PS4، ومحوّل رسوميات مشتق من shadPS4 يترجم أوامر GPU إلى Vulkan.

على Android (ARM64) لا يمكن تشغيل كود x86-64 مباشرة، لذلك **لا بد من مترجم تعليمات x86-64 → ARM64** يشغّل كود اللعبة فقط. هذا هو جوهر المشروع وأكبر مخاطره.

**المعمارية الموصى بها (هجينة):**
- طبقة التشغيل (`src/`) ومكتبة الرسوميات (`gpu/`) تُبنى **أصلياً لـ ARM64**.
- كود اللعبة وحده (x86-64) يُشغَّل عبر محرك ترجمة ديناميكية مدمج. المرشح الأول هو Box64 dynarec (ترخيص MIT، متوافق مع GPL).
- جسر (thunks) يربط حوالي 730 دالة نظام تستدعيها اللعبة بالتنفيذ الأصلي لها.

قبل ذلك يجب إثبات الجدوى بتجربة سريعة على جهاز حقيقي (Spike).

**عوائق تمنع بدء المرحلة B/C الآن:**
1. لا يوجد جهاز Android متصل (ADB) للاختبار.
2. Android SDK وNDK وCMake وGit غير مثبتة على هذا الجهاز.
3. ملفات اللعبة غير متوفرة (مطلوب: dump مفكوك التشفير من جهاز PS4 تملكه لـ CUSA13795 أو CUSA14876 مع تحديث 1.21).
4. خطر حرج غير محسوم: مساحة العناوين في أنوية Android (غالباً 39-bit أي 512GB)، بينما طبقة الذاكرة تستخدم عناوين حتى 0xFC00000000 (حوالي 1TB). يجب قياس ذلك على الجهاز.

---

## 1. What was actually inspected (evidence base)

| Source | How | Result |
|---|---|---|
| Workspace | `Get-ChildItem`, tool probe | Empty folder; no prior project; **no git, no Android SDK/NDK, no CMake/Ninja**; JDK 25 present; ~557 GB free |
| `Ryu7w7/OCTR-NitroFueled-PC` @ main (pushed 2026-12-06, GPL-2.0+) | Source ZIP downloaded and read: README, `docs/sacredfire/10-other-platforms.md`, `docs/sacredfire/15-isa-rewrite.md`, `docs/bbport/README.md`, `src/` listing, targeted greps | Full component map below |
| `Simon358/ctr-native-android` @ master (GPL-3.0) | Source ZIP: README_ANDROID, Gradle, CMake | PS1 decompilation, **armeabi-v7a/x86 only, OpenGL ES 3.0, SDL3**; useful only as an Android shell/SDL3 reference |
| Portuguese Android video (YouTube `G2_XWSYTVeY`) | oEmbed metadata only (page needs JS) | Title claims a "native" CTR NF port for Android, channel "Bruno Sousa f". **Technology unknown, not verifiable** |
| Web search | Existing CTR NF Android/ARM64 port, Box64 Android status, Android VA layout | No public source of a CTR NF Android port found. Box64 has an Android/bionic build and AVX/AVX2 in its dynarec |

Limitation: deep paths in the ZIP (e.g. parts of `gpu/shadps4/shader_recompiler`, `scripts/widescreen_data`) exceeded the Windows path-length limit and were not extracted. Git submodules (`imgui`, `LibAtrac9`, `xbyak`, `miniz`, `magic_enum`, `fsr-vulkan`) are not in the ZIP. A proper `git clone --recursive` is needed once git is installed.

## 2. How OCTR actually works (critical finding)

OCTR → GetLostIn CTR-NitroFueled-PC → **SacredFire** → **bbport** (Bloodborne native port) + **shadPS4** video core.

- **CPU: no emulation.** The PS4 is x86-64, so the game's original `eboot.bin` (CUSA13795/CUSA14876 v1.21) is converted offline into a flat image (`scripts/`). PS4 libc/Fios2 are linked in, and the image is mapped at `0x800000000` by a C loader (`src/probe.c`). The loader then *jumps into the game's x86-64 code*.
- **OS: HLE runtime.** About 730 PS4 system functions are reimplemented in C (`src/runtime_*.c`, ~100 files). They are called **directly by game code** using the x86-64 SysV ABI (`#define ABI __attribute__((sysv_abi))` in `runtime.h`).
- **TLS:** the game reads `%fs`/`%gs`. The loader sets the GS base per thread with `arch_prctl(ARCH_SET_GS)` (`runtime_thread.c:88`).
- **Memory:** guest user range `0x1000000000 – 0xFC00000000` (`runtime_memory.c:44-45`), low range from `0x0800000000`, `memfd_create` pool, `MAP_FIXED`, optional `userfaultfd`. Host thread stacks hint at `0x700000000000`.
- **ISA:** the image needs SSE4.2, POPCNT and AVX, plus MOVBE/BMI1/LZCNT/F16C. Missing sets are rewritten at load (`isa_rewrite.c`, `isa_emulate.c`).
- **Online/game hooks:** large runtime modules (`runtime_online_mode.c` 380 KB, `runtime_public_itemless.c` 259 KB, `runtime_race_options.c` 185 KB…) patch x86 code sites in the image and call back into host C.
- **GPU (`gpu/`):** vendored shadPS4 video core with ~200 bbport changes. It decodes PM4, recompiles GCN shaders to SPIR-V (sirit) and renders with Vulkan 1.3, with a two-stage multithreaded command pipeline. It includes FSR1/FSR3.1/DLSS bridges, a D3D11 path (Windows only) and an ImGui overlay. **x86-specific code inside it:** `x86intrin.h`/`immintrin.h` in about 8 files, Zydis decoder, and **xbyak (x86 JIT)** in `flatten_extended_userdata_pass.cpp`.
- **Audio/input:** SDL3 and LibAtrac9 (both portable to Android).
- **Launcher/tooling:** Python (`run.py` 90 KB, `scripts/patches.py`, `isa_rewrite.py` with iced-x86) and Bash. These do offline game preparation and must run on Android or be ported.
- **Measured upstream performance:** Steam Deck reaches 37–45 FPS with the 60 FPS patch. The limit is the GPU command thread at ~1400 draws/frame, not game code.

### Component reuse map

| Component | Android portability | Action |
|---|---|---|
| Game image (`eboot.bin`, x86-64) | ❌ Cannot run natively on ARM64 | Run through an x86-64→ARM64 dynamic translator |
| `src/probe.c` loader | ⚠️ Linux-like, but x86-only (jumps into guest, int3/SIGILL handling, GS base) | Rewrite the guest-entry and fault paths around the translator |
| `src/runtime_*.c` HLE (~730 imports) | ✅ Logic is portable C. ⚠️ `sysv_abi` calling convention and inline x86 in some files | Compile for ARM64; call through generated guest→host thunks |
| `runtime_thread.c` TLS (arch_prctl GS) | ❌ No GS on ARM64 | The translator emulates the FS/GS segment base per guest thread |
| `runtime_memory.c` | ⚠️ memfd OK on Android; userfaultfd blocked by SELinux; VA range risk | Keep, with the guest-range constraint verified on device |
| `isa_rewrite`/`isa_emulate` | N/A | Not needed: the translator implements MOVBE/BMI/AVX |
| `gpu/` shadPS4 core + shims | ✅ Vulkan renderer is portable. ⚠️ x86 intrinsics, xbyak JIT, D3D11/DLSS (Windows-only) | ARM64 build: sse2neon or scalar fallbacks, replace the xbyak pass, exclude D3D11/DLSS |
| Geometry-shader fur path (`06-fur.md`) | ⚠️ Needs the Vulkan `geometryShader` feature. Adreno exposes it; many Mali GPUs do not (not verified) | Device-dependent; needs a fallback on Mali |
| FSR1 / FSR3.1 | ✅ Vulkan compute | Keep (FSR1 first; FSR3 cost on mobile to be measured) |
| SDL3 audio/input, LibAtrac9 | ✅ | Reuse; SDL3 Android pattern from ctr-native-android |
| Launcher (Python/GTK/Windows) | ❌ | Replace with a native Android UI (Kotlin) plus a C++ port of the preparation steps (or embedded Python, to be decided in Phase B) |
| Online (RyuNET, Discord, machine-id fingerprint) | ⚠️ Third-party service with its own policy; machine-id differs on Android | Out of scope for v1 (offline first); revisit with the server operator |

## 3. Core question: how to run PS4 x86-64 code on Android ARM64

| Option | Expected compatibility | Effort | CPU cost | RAM | GPU | Risk | Maintainability |
|---|---|---|---|---|---|---|---|
| **A** Port the loader/runtime + x86→ARM64 translation of guest code only | High (same runtime as PC) | High | Guest code translated (estimate 30–70% of native, depends on dynarec quality); runtime and GPU lib native | Low overhead | Native renderer | Thunk ABI bridging, TSO memory ordering, signals | Good: tracks OCTR upstream |
| **B** Whole Linux x86-64 SacredFire under Box64/FEX (Winlator-style glibc container) | Medium–High | **Low–Medium** | Everything translated, including the GPU command thread (already the bottleneck on Steam Deck) | Higher (glibc rootfs, translation caches) | Vulkan wrapped to Android driver (Box64 wraps libvulkan) | Driver bridging bionic↔glibc, container permissions | Poor as a product; good as a **proof** |
| **C** Custom PS4 compatibility layer | — | Already exists: it *is* OCTR's `src/` | — | — | — | — | Reuse, don't rebuild |
| **D** Vulkan renderer on Android drivers | Required in every option | Medium | — | — | Adreno 7xx: Vulkan 1.3. Mali: feature gaps (geometry shader) | Driver bugs; Turnip as alternative on Adreno | Shared with shadPS4 upstream |
| **E** SDL3 + NDK for app shell, input, audio | Required in every option | Low | — | — | — | Low | High |
| **F = A + D + E (recommended product architecture)**, using **B as Phase-B spike** | | | | | | | |

### Recommendation

1. **Spike first (go/no-go, about 1–2 weeks of device time):** run the *unmodified* Linux x86-64 SacredFire build under Box64 on a Snapdragon 8 Gen 2/3 device (Termux + glibc container + Adreno/Turnip Vulkan). This proves, without writing port code, that:
   - the guest image boots on ARM64 under translation (TLS, AVX, signals);
   - guest memory fits the device's VA space;
   - the renderer works on the Android Vulkan driver;
   - it gives a baseline FPS.

   This is a measurement tool, not the product.
2. **Product: hybrid native build (option F).**
   - `src/` and `gpu/` are cross-compiled for `arm64-v8a` with the NDK.
   - An embedded translator (candidate: Box64 dynarec core, MIT; alternative: FEX-Emu, MIT) executes only the guest image.
   - Each of the ~730 import addresses resolves to a trampoline that the translator recognizes. It marshals x86 SysV registers to AArch64 AAPCS and calls the native function. Guest callbacks (thread entry, sort comparators, hooks) go the other way.
   - This keeps the expensive part (GPU command processing, shader recompiler) native. That is the decisive performance argument against option B.
3. **Do not** replace the engine with the PS1 decompilation (prohibited by the brief, and not equivalent).

## 4. Critical risks (must be resolved by measurement)

| # | Risk | Evidence | Test to resolve |
|---|---|---|---|
| R1 | **Virtual address space.** Many Android arm64 kernels use a 39-bit VA (512 GB = 0x8000000000). The guest range goes up to 0xFC00000000, and host stacks hint at 0x700000000000 | `runtime_memory.c:44-45`, `runtime_thread.c:217`; kernel docs | On device: try `mmap(MAP_FIXED_NOREPLACE)` at guest addresses. Then check which addresses the game *actually* uses (probe log) and whether allocations can be constrained below 512 GB |
| R2 | **Memory ordering.** x86 TSO vs ARM weak ordering in a multithreaded game | General | Translator strong-memory modes; per-block heuristics; measure the cost |
| R3 | **Guest↔host ABI bridging** for ~730 imports plus varargs, callbacks and long jumps | `ABI` macro, 1033 ABI/asm occurrences in `src/` | Thunk generator from `import_names.inc`; unit tests per signature class |
| R4 | **Signals/faults:** the runtime relies on SIGSEGV/int3 handlers inside guest code | `probe.c`, `isa_emulate.c` | Translator must deliver precise guest faults |
| R5 | **GPU features:** geometry shaders (fur), Vulkan 1.3 extensions, shaderInt64 etc. on Adreno/Mali | `10-other-platforms.md`, `vk_instance.cpp` | `vulkaninfo` on target devices; fallback list |
| R6 | **Performance:** the Steam Deck is already GPU-thread-bound at 37–45 FPS (60 FPS patch) | README | Native ARM64 GPU lib + profiler; 30 FPS is the realistic first target, 60 FPS on 8 Gen 3 is unproven |
| R7 | **x86-only pieces in `gpu/`** (xbyak JIT pass, intrinsics, Zydis) | grep | Port or replace; check upstream shadPS4 ARM64 work |
| R8 | **Offline preparation tooling** is Python/Bash with iced-x86 | `run.py`, `scripts/` | Run on the PC once and import the result, or port to C++/embedded Python |
| R9 | **Thermal/memory:** guest direct memory 4.5–5.5 GB plus translator caches and textures | README (Neo: 5568 MiB) | Target 12 GB+ RAM devices first |
| R10 | **Licensing:** GPL-2.0+ project, MIT translators, Box64 compatible; DLSS and D3D11 excluded | LICENSE files | License manifest in repo |

## 5. Portuguese Android build: what can be learned, and how

Known: only the title (claims "native port") and the channel. Not known: technology, base project, whether it uses Box64/FEX, a Winlator-like container or something else.

To learn more **without bypassing any protection**, the user can provide:
1. The APK file (from a source they trust and are allowed to use). From it, non-invasive inspection is enough: `AndroidManifest.xml`, the list of `lib/arm64-v8a/*.so` names (e.g. `libbox64`, `libFEX*`, `libvulkan_freedreno` would reveal the stack), asset names, min SDK.
2. `adb logcat` from a run on the user's device (tags reveal the runtime).
3. If the build derives from SacredFire/OCTR (GPL), its distributor must provide the source on request. Asking for it is the legitimate route.

No decompilation of protected code and no DRM work is planned.

## 6. Feasibility verdict

| Item | Status |
|---|---|
| Source architecture understood | PASS (documented from source) |
| Reusable components identified | PASS |
| Android-incompatible components identified | PASS |
| Architecture chosen (pending spike) | PASS (decision); **NOT TESTED** on device |
| Guest code runs on ARM64 | **BLOCKED** (no device, no game files) |
| VA-range risk R1 | **BLOCKED** (needs device) |
| Android build environment | **BLOCKED** (SDK/NDK/CMake/git missing) |
| Portuguese build analysis | **BLOCKED** (no APK/logs) |

**Overall: feasible in principle. The architecture is a decision, not yet a proof.** Per the brief ("لا تبدأ تنفيذ بنية غير مثبتة الجدوى"), Phase C does not start until the spike passes.

## 7. What is needed from the user

1. An Android ARM64 device (8 Gen 2/3 preferred) with USB debugging, connected over ADB.
2. Permission to install on this PC: Git, Android Studio (or SDK cmdline-tools), NDK r27+, CMake, Ninja.
3. A legally obtained, decrypted dump of CUSA13795 or CUSA14876 plus the 1.21 update, from their own console, kept outside the repo.
4. Optional: the Portuguese APK and/or its logcat.
