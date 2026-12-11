# v0.5.14 — APK Analysis

Evidence files: `metadata/v0.5.14.*`, `metadata/elf/v0.5.14.*`. The original APK was not modified.

## File
| Field | Value |
|---|---|
| File | `CTR-NitroFueled-Android-v0.5.14.apk` |
| Size | 202,805,046 bytes |
| SHA-256 | `78f7a6cea9a37c20ab6c4f86d77145831887c79a68558f04e0b4d1d677a48568` |

## Package — FACT
| Field | Value |
|---|---|
| Package | `com.brunosousaf.port.ctr` |
| versionName / versionCode | 0.5.14 / 25 |
| minSdk / targetSdk / compileSdk | 28 / **28** / 35 |
| ABIs | `arm64-v8a` only |
| Flags | Same as v0.4.0 (debuggable, extractNativeLibs, legacy storage, isGame) |
| Permissions | **INTERNET, ACCESS_NETWORK_STATE** (new), READ/WRITE_EXTERNAL_STORAGE |
| Activities | MainActivity, GameActivity (unchanged attributes) |
| Services / Receivers / Providers | none |
| Signing | Same certificate as v0.4.0 (v3 scheme, `CN=CTR Android dev`) |

## Java classes (from dex string table) — FACT
v0.4.0 set plus **`DriverManager`, `Diagnostics`, `MenuKeyboard`**. JNI exports of `libbbpresent.so`: `BbPresent.nativeStart/nativeSetSurface/nativeFrames/nativeShutdown`.

Strings show use of:
- `OPEN_DOCUMENT_TREE` / `OPEN_DOCUMENT` (game folder selection via SAF);
- `ProcessBuilder` + `/system/bin/sh` + `run-ctr.sh` / `prepare-ctr.sh` (spawns the game as a child process);
- `AudioTrack`, `SurfaceView`/`SurfaceHolder`, `MotionEvent`/`KeyEvent`, `ThermalStatus`, `BATTERY_CHANGED`, `MessageDigest SHA-256`;
- `CUSA13795`/`CUSA14876`, `eboot.bin`, `param.sfo` (game check);
- IPC endpoints `pad.state`, `audio.fifo`, `bbpresent.sock`, `menu.state`.

## runtime.tar (v0.5.14) — FACT
162,949,120 bytes; `runtime.version` = `a86a3e1733917df2`. Same layout as v0.4.0 plus:
- `drivers/turnip-a7xx/` (Mesa 26.3.0-devel `35b085c`, Adreno 6xx/7xx, 6 listed patches, "built for the Bloodborne Android app's native process")
- `drivers/turnip-a6xx/` (Mesa Turnip v25.3.0-R11, `vulkan.ad07xx.so`)
- `drivers/panvk/` (Mesa PanVK for Mali CSF v10–v14, minApi 35, with MIT/GPL license texts and full provenance)
- `prep/run.py` (798-line subset of OCTR's launcher), `prep/online_android.py` (RyuNET online setup)
- `run-ctr.sh` grows from 6,586 to 9,548 bytes (online, driver auto-selection, menu state/language)

The full launch flow is documented in [RUNTIME_ARCHITECTURE.md](RUNTIME_ARCHITECTURE.md).
