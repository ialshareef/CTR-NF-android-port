# v0.4.0 — APK Analysis

Evidence files: `metadata/v0.4.0.*`, `metadata/elf/v0.4.0.*`. The original APK was not modified; analysis ran on extracted copies.

## File
| Field | Value |
|---|---|
| File | `CTR-NitroFueled-Android-v0.4.0.apk` |
| Size | 152,669,363 bytes |
| SHA-256 | `b9aa3bc9a34b52e9c94b924d38da7a658d9def16aad7e2837e6a0510c00c1ea1` |

## Package (aapt2 dump badging) — FACT
| Field | Value |
|---|---|
| Package | `com.brunosousaf.port.ctr` |
| Label | CTR Nitro-Fueled |
| versionName / versionCode | 0.4.0 / 4 |
| minSdk / targetSdk / compileSdk | 28 / **28** / 35 |
| ABIs | `arm64-v8a` only |
| Flags | `debuggable=true`, `isGame=true`, `extractNativeLibs=true`, `requestLegacyExternalStorage=true`, `allowBackup=false` |
| Permissions | READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE |
| Activities | `MainActivity` (launcher, exported, landscape), `GameActivity` (not exported, singleTask, landscape) |
| Services / Receivers / Providers | none |
| Meta-data | `android.game_mode_config`, `author`, `author_channel` |

## Signing — FACT
v3 scheme only; 1 signer; `CN=CTR Android dev` (self-signed, RSA-2048, SHA256withRSA), valid 2026-10-23 → 2054-03-10. Cert SHA-256 `94:68:31:1C:…:81:C7:81:BD`. `AUTOR.txt` states the app detects modified copies and refuses to start the game. **Not tested and not bypassed.**

## Contents
| Path | Size | Role |
|---|---|---|
| `classes.dex` | 130,540 | Java UI/launcher (package `com.brunosousaf.port.ctr`: MainActivity, GameActivity, GameImporter, BbPresent, AudioBridge, PadBridge, TouchController, TouchEditor, Settings, SettingsPanel, PerfHud, CtrUi, Runtime, Integrity) |
| `lib/arm64-v8a/libbbpresent.so` | 56,864 | The only JNI library: frame presenter to `ANativeWindow` |
| `assets/runtime.tar` | 113,899,520 | The whole native runtime (unpacked to app files at first start, per `run-ctr.sh` comments) |
| `assets/runtime.version` | 17 | `9ce156c18a253782` (= first 16 hex digits of runtime.tar's SHA-256) |
| `assets/keyart.jpg`, `assets/trailer.mp4` | 0.8 MB, 34.7 MB | Promotional media (likely third-party copyrighted game art; not to be reused) |
| `res/` | 30 files | Touch button images, icon |

## runtime.tar (v0.4.0) — FACT
`bionic/bin/bb-probe` (1.77 MB), `bionic/lib/libbbgpu.so` (27.7 MB), `libbbcpu.so` (3.09 MB), `libSDL3.so`, `libc++_shared.so`, `bionic/bin/kgsl-chip-id`, `drivers/turnip/libvulkan_freedreno.so` (Turnip Gen8 V37, Adreno 8xx only), CPython 3.14 for Android (`python/`, 685 lib entries), `prep/` (OCTR prep scripts and patches), `shaders/recipe*.zip`, `run-ctr.sh`, `prepare-ctr.sh`, `bbport.default.ini`.

Differences from v0.5.14: see [VERSION_COMPARISON.md](VERSION_COMPARISON.md).
