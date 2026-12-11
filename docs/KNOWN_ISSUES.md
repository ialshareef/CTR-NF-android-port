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
