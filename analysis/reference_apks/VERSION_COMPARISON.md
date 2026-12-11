# v0.4.0 vs v0.5.14

| Item | v0.4.0 | v0.5.14 | Change |
|---|---|---|---|
| APK size | 152,669,363 | 202,805,046 | +50.1 MB |
| APK SHA-256 | `b9aa3bc9…c1ea1` | `78f7a6ce…48568` | — |
| versionCode / Name | 4 / 0.4.0 | 25 / 0.5.14 | 21 builds apart |
| min/target SDK | 28 / 28 | 28 / 28 | same |
| Permissions | storage ×2 | + INTERNET, ACCESS_NETWORK_STATE | online play added |
| Activities / services | 2 / 0 | 2 / 0 | same |
| Signing cert | CN=CTR Android dev | same cert | same |
| classes.dex | 130,540 | 181,992 | + DriverManager, Diagnostics, MenuKeyboard |
| res files | 30 | 38 | + touch buttons: up/down/left/right, l3, r3, drift_auto, online |
| runtime.tar | 113,899,520 | 162,949,120 | +49 MB, almost all GPU drivers |
| `libbbpresent.so` | 56,864 | 56,864 | different hash, same symbols |
| `bb-probe` | 1,773,048 | 1,776,056 | rebuilt; +2 exports `runtime_pad_menu_input/scale` |
| `libbbgpu.so` | 27,694,000 | 27,720,872 | rebuilt; +6 symbols |
| `libbbcpu.so` (FEXCore) | 3,088,936 | identical | **unchanged** |
| `libSDL3.so`, `libc++_shared.so`, `kgsl-chip-id`, python3 | — | identical | unchanged |
| Turnip Gen8 (a8xx) | present | identical | unchanged |
| Turnip a7xx / a6xx / PanVK (Mali) | — | added | **wider GPU coverage** |
| prep scripts | — | + `run.py` (OCTR subset), `online_android.py` | online |
| `prepare_android.py` | 2 variants per res | 4 variants (unlock × online) | online patch files |
| `run-ctr.sh` | Turnip if present, else system | auto driver by `gpu_model`, online, menu state, PT-BR menu default | — |
| shaders recipes, `bbport.default.ini`, patches XML | — | identical | unchanged |

## What changed, precisely
1. **Compatibility:** Mali (PanVK, needs API 35) and Adreno 6xx/7xx drivers were added, with automatic selection. v0.4.0 effectively targeted Adreno 8xx plus the system driver.
2. **Online:** RyuNET support (permissions, Python setup, `-online` patch variants).
3. **UX:** in-game port menu keyboard (MenuKeyboard / `menu.state`), more touch buttons (L3/R3 opens the port menu, d-pad, auto-drift), Diagnostics.
4. **Not changed:** the CPU translator (libbbcpu/FEXCore) and the performance-related defaults (`bbport.default.ini`). No evidence of CPU-side performance work between the two. The GPU library was only rebuilt.

"Newer is better" does not hold in every respect. v0.5.14 adds network access and a network-facing setup path. It also defaults the port menu to Portuguese, and makes 4× more patch files at preparation time (longer first import).
