# Reference APK vs OCTR-NitroFueled-PC

OCTR reference: `sources/OCTR` @ `309417bd` (2026-12-06), compared with the APK's contents.

## Shared components
| Component | OCTR (PC) | APK | Evidence |
|---|---|---|---|
| Loader + HLE runtime (`src/`) | `sacredfire(.exe)` x86-64 | `bb-probe` ARM64 | strings "bbport"/"SacredFire", OCTR's `BB_*` env names, CLI flags `--import-names --content-profile --patches --app0 --user` |
| GPU library (`gpu/`, shadPS4 core) | `libbbgpu.so`/dll x86-64 | `libbbgpu.so` ARM64 | same soname, "shadps4" strings, `bbgpu_*` API |
| Game patches XML | `patches/*.xml` | `prep/patches/*.xml` | **all 6 byte-identical** (ignoring CRLF) |
| Prep scripts | `scripts/*.py` | `prep/scripts/*.py` (33 files) | 9 identical; 24 differ (largest: patches.py 192 lines, button_prompts.py 402). **Inference:** taken from an older OCTR snapshot (OCTR moves fast) |
| Launcher logic | `run.py` (1,670 lines) | `prep/run.py` (798 lines) | subset for online setup |
| Shader recipe | `shaders/recipe.zip` | `shaders/recipe.zip` + `recipe-android.zip` | phone permutations added |

## Rebuilt for Android
- `bb-probe`, `libbbgpu.so`: NDK r29, API 30, clang 21.
- SDL3 (Android build).

## New / replaced on Android
| PC | Android replacement |
|---|---|
| Native x86-64 execution of the eboot | **FEXCore embedded in `libbbcpu.so`** with a `guest_cpu_*` API |
| `isa_rewrite` / `isa_emulate` (missing-ISA patching) | Unnecessary: FEX implements the ISA (isa_rewrite.py still shipped) |
| arch_prctl GS TLS | `guest_cpu_set_gs` |
| SIGSEGV handlers in guest code | `guest_cpu_handle_fault` → `bbgpu_handle_fault` |
| Desktop Vulkan driver | Bundled Mesa Turnip/PanVK, or system driver |
| SDL window/present | Unix-socket frame transport to the app's Surface (`libbbpresent`) |
| SDL audio | FIFO → Java AudioTrack |
| SDL pads / keyboard | Java pad bridge → `pad.state` (`BB_ANDROID_INPUT`) |
| Windows/GTK launcher | Java UI + CPython 3.14 running the prep scripts on device |
| D3D11 renderer, DLSS, FSR3 | Not shipped (FSR1 default) [I: not verified that removed] |

## x86-64 vs ARM64
- PC: zero translation cost. Android: every guest instruction passes through the FEX JIT (block cache in `FEX_APP_CACHE_LOCATION`).
- TSO vs weak memory ordering: handled by FEXCore [I].
- x87 / 80-bit floats: SoftFloat extF80 is linked in libbbcpu [F].
- The GPU library runs natively on ARM64 in both cases. The GPU command thread (OCTR's known bottleneck) is not translated. **This confirms the hybrid design.**

## Role of Vulkan
On both platforms the PS4 GPU work (PM4 + GCN shaders) becomes Vulkan + SPIR-V through the same shadPS4-derived core. Android adds:
- driver choice (Turnip vs stock);
- tile-based GPU concerns (render-pass breaks on Adreno: one recording thread);
- a socket present path instead of a Vulkan swapchain owned by the game process [I: libbbgpu links libnativewindow, so it may also render to a Surface in some modes].
