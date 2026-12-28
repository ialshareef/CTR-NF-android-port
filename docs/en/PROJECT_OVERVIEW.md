# Project overview

**English** · [العربية](../ar/PROJECT_OVERVIEW.md)

The goal is to run the PS4 game *Crash Team Racing Nitro-Fueled* on Android phones from the player's own copy, with
nothing taken from the game included in the app.

## How it works

```
Android app (Java: launcher, touch/gamepad, settings)
  └─ starts liboctr.so as a child process ─── OCTR loader: loads your eboot.bin with the boot files from OCTR PC,
       │                                       provides the PS4 system functions the game calls
       ├─ libbbcpu.so  FEX JIT: runs the game's x86-64 code on ARM64
       ├─ libbbgpu.so  shadPS4 renderer: PS4 GPU commands → Vulkan
       │     └─ libvulkan_freedreno.so  Mesa Turnip, the Vulkan driver for Adreno
       └─ libbbpresent.so  frames → the app's surface (with frame pacing); sound through a pipe; pad state from a file
```

- [OCTR](https://github.com/Ryu7w7/OCTR-NitroFueled-PC) is the PC loader this port is based on (0.9.14, `ba02756`, with this
  repo's `port/patches`).
- BBA 1.2.0 and FEX 2609.1 provide the CPU bridge and the Android presentation path.
- Game patches (resolutions, motion blur, mods) are compiled against the exact bytes of your `eboot.bin` and are
  applied in memory. Game files are never changed.

## Repository map

| Folder | Content |
|---|---|
| `port/app` | The Android app and its build script |
| `port/patches` | Patches on OCTR for Android |
| `tools/mods` | Builds the resolution/mod packages from your `eboot.bin` |
| `tests` | Device tests (bridge, GPU, picture, presenter, performance) |
| `analysis` | Detailed technical reports (Arabic), one per phase |
| `docs/en`, `docs/ar` | User documentation |
| `release/<version>` | Release notes and checksums (APKs are on GitHub Releases) |

## Measured on REDMAGIC 9 Pro (Adreno 750)

- Races at a steady 30 FPS, the game's own target on PS4.
- Saver 900p: 26 % less power and 37 % slower heating than 1080p.
- Frame pacing v2: 94.5–96.5 % regular frames. It is the default because the alternative tested worse.

The figures and methods are in `analysis/`
(e.g. `CTR_ANDROID_FEATURE_EXPANSION_AND_OPTIMIZATION.md`, `CTR_ANDROID_FRAME_PACING_VALIDATION.md`).
