# Known Issues / Open Risks

| ID | Issue | Status |
|---|---|---|
| R1 | Guest VA range up to 0xFC00000000 vs 39-bit (512 GB) Android kernels; host stacks at 0x700000000000 | BLOCKED (needs device) |
| R2 | x86 TSO vs ARM memory ordering under translation | NOT TESTED |
| R3 | ~730 guest→host imports need ABI thunks | Design pending |
| R4 | Runtime relies on guest-precise SIGSEGV/int3 | NOT TESTED |
| R5 | Geometry shaders (character fur) likely unavailable on Mali | NOT TESTED |
| R6 | Upstream is already GPU-thread-bound on Steam Deck | NOT TESTED on Android |
| R7 | `gpu/` contains xbyak JIT, x86 intrinsics, Zydis | Port needed |
| R8 | Offline prep tooling is Python/Bash (iced-x86) | Decision in Phase B |
| ENV-1 | Toolchain installed 2026-12-11 (Git, CMake, Ninja, SDK platform 36, build-tools 37.0.0, platform-tools, NDK 30.0.16248370) | RESOLVED |
| ENV-3 | FEXCore/Mesa cross-builds need Linux tooling (Meson); no Linux build host yet | BLOCKED (needs approval for WSL2) |
| ENV-2 | Windows path-length limit broke parts of ZIP extraction | Use `git clone` with `core.longpaths=true` |
| SRC-1 | Portuguese Android build analysed: OCTR (ARM64 NDK) + FEXCore (`libbbcpu`) + Mesa Turnip/PanVK + CPython; see analysis/reference_apks/ | RESOLVED |
| SRC-2 | Source of the `guest_cpu_*` FEXCore bridge: found in ducvd89/Bloodborne-Android (GPL-2.0+), `cpu/guest_cpu_fex.cpp` at tag android-1.2.0; see analysis/reference_apks/BLOODBORNE_ANDROID_SOURCE.md | RESOLVED |
| ENV-4 | FEX-2609.1 CMake requires Python >= 3.9 (`CMakeLists.txt:399`); no Python and no WSL on the host. Configure with NDK r30 reached compiler checks and stopped there | BLOCKED (needs approval to install Python or WSL2) |
| SRC-3 | Reference APK `libbbgpu.so` imports only 4 `guest_cpu_*` functions (no `host_function`/`code`/`invalidate`) and `bb-probe` imports no `invalidate`/`hook`: the APK's OCTR adaptation is partial/different from BBA 1.2.0; not proof that all OCTR features run under FEX | OPEN (see analysis/FEX_CTR_COMPATIBILITY_REPORT.md U1) |
| PORT-1 | OCTR `src/` ARM64 syntax check: 64/71 pass; x86intrin (`runtime_kernel.c`), cpuid/`#error`/x86 ucontext/glibc mallopt (`probe.c`), cpuid (`cpu_check.c`), `asm/prctl.h` (`runtime_thread.c`); SDL3/lzma missing deps | OPEN (planned P3a) |
| PORT-2 | `SYS_close_range` needs Linux 5.9+; many Android kernels are 4.19/5.4 | OPEN (fallback needed) |
