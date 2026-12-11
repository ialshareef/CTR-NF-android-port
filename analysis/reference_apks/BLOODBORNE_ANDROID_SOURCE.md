# Source of the guest_cpu / FEXCore bridge: Bloodborne-Android

Date 2026-12-11. Found through the GitHub API (public data only). Reference clone: `sources/Bloodborne-Android` (`--depth 1`, git-ignored, read only).

## Facts
| Item | Value |
|---|---|
| Repo | [ducvd89/Bloodborne-Android](https://github.com/ducvd89/Bloodborne-Android), fork of `deadinside28/bloodborne_pc` (bbport) |
| License | GPL-2.0-or-later |
| HEAD read | `307fbf99` (2026-12-07), release line android-2.4.1 |
| API | `src/guest_cpu.h`: the same `guest_cpu_*` functions that the CTR APK's `libbbcpu.so` exports (init, code, host_function, call, thread_stack, set_gs, abandon, thread_end, return_address, stack_pointer, signal_regs, host_pc, handle_fault, hook, invalidate, tsc, tsc_frequency) |
| FEXCore backend | `cpu/guest_cpu_fex.cpp` (GPL-2.0+, ~20 KB) + `cpu/bbcpu.cmake`, `cpu/fex_project.cmake`, `cpu/host_call_arm64.S`. Present at tags `android-0.5.2` … **`android-1.2.0`** (commit `0ca25cb6`, FEX submodule pinned at `9fbdc00b`) |
| FEX removed | Android 2.0.0 (2026-10-24): replaced by ahead-of-time recompilation (`cpu/guest_cpu_aot.cpp` + `tools/recomp` = [Bloodborne-android-rebuild-tool](https://github.com/ducvd89/Bloodborne-android-rebuild-tool), GPL-3.0). `libbbcpu.so` went from 3.9 MB (with FEX) to 123 KB |
| Android tooling (open) | `tools/android/`: `build_bionic.sh`, `aarch64-toolchain.cmake`, `build_turnip*.sh` + `mesa-patches/`, `run-bionic.sh`, `frontend/` (Java app source, `jni/bbpresent/bbpresent.c`, AudioBridge, PadBridge, DriverManager…), `check_bionic_symbols.sh` |
| Mechanism (from source header) | Host functions are reached from guest code through stubs ending in `syscall`, dispatched by FEX's `HandleSyscall`. Guest functions are called with `Context::HandleCallback`. Each host thread has its own guest CPU state |

## What this means for the CTR reference APK
- **Inference (strong):** the CTR APK (libbbcpu.so 3.09 MB with FEXCore, unchanged between v0.4.0 and v0.5.14) was built from the **FEX-era Bloodborne-Android CPU backend** applied to OCTR. The file names match (`bbpresent`, `AudioBridge`, `PadBridge`, `DriverManager`, `kgsl-chip-id`, `run-*.sh`, the Turnip patch paths in `meta.json`).
- The whole Android layer, which we thought we would have to write ourselves, **exists as GPL-2.0+ source**.

## Updated plan
| Path | Description | Pros | Cons |
|---|---|---|---|
| **J (JIT): FEX backend** from `android-1.2.0` + OCTR `src/`/`gpu/` | Same as the CTR reference APK | Proven on CTR by the reference app; nothing to prepare per game; GPL-compatible | Slower than AOT; FEX build needs Linux tooling |
| **A (AOT): recompiler** from 2.x + rebuild tool | Game code compiled ahead of time to ARM64 on the phone or PC | Faster and cooler (no JIT); the current direction upstream | Tuned for Bloodborne: hooks, variants and ABI checks would need CTR work; ~6 min build on device |

**Recommendation:** start with **J**, the shortest proven path, to reach boot on CTR. Evaluate **A** in Phase H (optimization), once CTR runs.

## License notes
OCTR (GPL-2.0+), Bloodborne-Android (GPL-2.0+), FEX (MIT), Mesa (MIT) and the rebuild tool (GPL-3.0) can be combined only in a GPL-3.0-compatible way if the GPL-3.0 tool code is linked in. Distributing binaries requires providing source. Not a legal opinion.
