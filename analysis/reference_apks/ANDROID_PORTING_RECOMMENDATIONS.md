# Android Porting Recommendations

## Answers to the study questions
| Question | Answer | Basis |
|---|---|---|
| Can the APK's runtime be an architectural reference? | **Yes.** Its structure is fully readable from shipped scripts and ELF interfaces | [F] |
| Can we build on the same technology? | **Yes.** Every component is open source upstream: OCTR (GPL-2.0+), FEXCore (MIT), Mesa Turnip/PanVK (MIT), SDL3 (zlib), CPython (PSF) | [F] licenses of upstream projects |
| Can we use its libraries legally? | Upstream licenses would allow redistribution, but **we should not ship the author's binaries.** (1) They are signed builds with a tamper check, and we will not interfere with that. (2) bb-probe/libbbgpu are GPL-2.0+ derivatives: we can request their source from the distributor under the GPL, but no source URL or OCTR/FEX license text ships in the APK (only Mesa's). (3) Building from upstream source is the clean path | [F] contents; this is not a legal opinion |
| Does it run the original game code? | **Yes.** It prepares the user's own `eboot.bin` into `boot-linked.bin` and runs it | [F] scripts |
| Is there an instruction translation layer? | **Yes: FEXCore** inside libbbcpu.so, exposed as `guest_cpu_*` | [F] symbols |
| How do the app and engine communicate? | Separate process via ProcessBuilder. Frames over a unix socket (`bbpresent.sock`), pad state file, audio FIFO, menu state file, env vars | [F] names; [I] data formats |
| What must we build ourselves? | (1) A `libbbcpu` equivalent: FEXCore embedding + `guest_cpu_*` API + thunks. (2) An Android build of OCTR `src/` and `gpu/` (NDK). (3) Present/audio/input bridges. (4) An Android UI. (5) Game import and prep on device. (6) Driver packaging | — |

## Engineering decision: **D (hybrid), concretely B + A**
- **B:** port OCTR's components (`src/` → loader/runtime, `gpu/` → libbbgpu) to the NDK from current upstream source.
- **A:** reproduce the discovered architecture independently. Embed upstream FEXCore (MIT) behind our own CPU-bridge API. Bundle upstream Mesa Turnip built from source with documented patches. Run the prep scripts with an embedded CPython, or port them.

This is exactly the hybrid proposed in Phase A. The reference APK is now **evidence that it works on real phones** (author-reported 34–48 FPS on an S25 Ultra at 480p).

### Improvements over the reference (proposed)
| Area | Reference | Ours |
|---|---|---|
| targetSdk 28 (needed to exec binaries from app data) | Sideload only, legacy storage | Ship `bb-probe` as `libbbprobe.so` in `nativeLibraryDir` (exec allowed at targetSdk ≥ 29). Raise target to 35; use SAF and scoped storage |
| `debuggable=true` in release | yes | release builds non-debuggable |
| Python 3.14 runtime (~40 MB+) on device just for prep | yes | Phase B decision: keep it (fastest, tracks OCTR) or port prep to C++ later |
| Separate-process IPC via files/sockets | yes | Keep (crash isolation, restart code 75), document the formats ourselves |
| Promotional game media inside the APK | trailer/keyart | Not included |
| Online (RyuNET) | yes | Deferred; offline first |

## Blockers / prerequisites before Phase C
1. **Device:** an ARM64 phone with USB debugging (Adreno 7xx/8xx preferred).
2. **Game dump** (own console, CUSA13795/CUSA14876 + 1.21) to test boot.
3. **FEXCore embedding effort:** the `guest_cpu_*` layer is the author's own work and its source is not in the APK. Our options:
   - (a) request the GPL source of bb-probe from the distributor (the thunk side lives in the GPL runtime);
   - (b) look for the "Bloodborne-Android" project that the driver metadata credits (likely an open bbport Android port with the same design);
   - (c) write it ourselves against FEXCore's public API.

   Recommended order: (b) → (a) → (c).
4. **Toolchain:** NDK 30 is installed; FEX and Mesa cross-builds need Linux tooling (Meson). Plan a WSL2 or Linux build host (needs your approval).
