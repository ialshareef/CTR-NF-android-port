# European edition (CUSA14876) 720p: investigation and implementation

Date: 2026-12-21. Status: **implemented, verified offline and on the phone in one controlled race** (see the device
result below and `DEVICE_VERIFICATION_REPORT.md`).

## Question
The European executable had no resolution patch: the app refused every size but 1080p for it
(`Mods.resolutionProblem`), and earlier EU races (older builds, cold shader cache) ran at about 16–23 FPS at 1080p. Can the USA 720p patch be adapted
safely, without reusing USA offsets blindly?

## What the USA 720p patch does
Three writes, built by OCTR's `scripts/patches.py` (`render_patches`), each located by a code signature:
| Write | USA address | Bytes | Meaning |
|---|---|---|---|
| render scale | `0x017aa662` | `b8 abaa2a3f` | `mov 0x48(%r12),%eax` becomes `mov $0.6667f,%eax`: the PS4 Pro path's render scale is a constant 720/1080 |
| output double, 1 | `0x017aa648` | `90 90` | removes `add %ecx,%ecx` (the Pro path doubles the output width) |
| output double, 2 | `0x017aa658` | `90 90 90` | removes `add %r8d,%r8d` (height) |
It changes only the size the scene is rendered at, through the game's own Pro-mode scale (`BB_NEO=1`). No physics,
camera, timing or game logic is touched; the picture is still output at 1920×1080 and upscaled (FSR 1).

## Evidence from the user's own executables (read on the PC, never modified)
USA `a12aefe3…01de` (CUSA13795 1.21), EU `39d716b7…b3f5` (CUSA14876 1.21), both from the phone.

1. **Each signature matches exactly once in EU** (OCTR's `locate` refuses zero or several matches):
   render scale `0x017aa652`, output double `0x017aa638`, output size `0x017a9d51`, GPU heap `0x01fbb918` — each USA
   site minus `0x10` (heap: minus `0x20`).
2. **The surrounding code is the same function.** The 64 bytes around each site are byte-identical. Disassembled
   from the signature on (21 and 25 instructions): every instruction is identical apart from branch targets, all
   moved by the same `0x10`/`0x20`; RIP-relative data references resolve to the **same absolute addresses**
   (e.g. `0x2ef2600`), and the structure offsets the patch relies on (`0x540`, `0x544`, `0x548`) are the same.
3. **The patch values are the edition-independent constants** (a float and NOPs); only the addresses differ.

Conclusion: the EU code at these sites is the USA code shifted by 0x10. Porting through OCTR's signature search is
supported by the evidence; the USA addresses are never used for EU.

## Implementation
- `tools/mods/make_packages.py`: with the EU `param.sfo` beside the executable it builds only
  `graphics-CUSA14876/{graphics.json, render-480/720/1440/2160.bin}`; `graphics.json` names the edition (`"title"`)
  and the executable's SHA-256. The strict check stops the tool if any patch site does not match exactly once.
  The USA output is byte-identical to the files already on the phone (regression check); USA `graphics.json` only
  gains the `title` field.
- `port/app/Mods.java`: `graphicsFolder(title)` (USA `graphics/`, EU `graphics-CUSA14876/`) and
  `graphicsFilesProblem(...)`: files are used only for a known edition, the same format, the edition they name (files
  without a title are USA files) and the exact executable (SHA-256). The motion-blur patch and the mods stay USA-only.
- `GameLocator.APP_FOLDERS` skips `graphics-CUSA14876` when searching for game copies; launcher texts updated.
- Tests: `tests/launcher/GraphicsFilesTest.java` (21 checks: folders, acceptance and every refusal, the BBPATCH2 file).

## Device result (2026-12-21, REDMAGIC 9 Pro, Balance mode, test save `trials/eu-t1`)
Test APK `0.9.0-beta-eu720-test` (`b584ff83…`, release key, never published) installed with `adb install -r`;
`graphics-CUSA14876/` pushed (four small files, no game data); EU read in place from `Download/CTR-EU`.
- The launcher showed "performance · 720p" for Europe; the start log shows `BB_NEO=1` and
  "Patches: 3 writes, 10 bytes applied"; the game's depth target is 1280×720 (render size), output 1920×1080.
- One race on Crash Cove (171 s): **29.99 FPS**, 1% low 28.1 FPS, worst frame 77 ms (3 frames over 50 ms), GPU mean
  **566 MHz** at 75.8 % busy, skin max 40.0 °C, thermal status 0, no device loss, Vulkan errors, timeouts or allocation
  failures. Picture normal in screenshots (softer than 1080p, as on the USA edition).
- EU 1080p with the public 0.9.0-beta, same track and method: 30.00 FPS, GPU mean 725 MHz at 79.9 % busy, skin max
  40.1 °C. So on this phone 720p does not raise the frame rate (both hold the 30 FPS cap) but lowers the GPU clock
  by about 22 %, which is what the Performance preset is for (heat and power headroom in long sessions).
- Afterwards the public 0.9.0-beta was reinstalled and the pushed files removed.

## What is not proven yet
- 900p ("Saver", the 720p patch with a different constant) and 480p on EU: not tested on the phone.
- A long EU session at 720p; a human-driven race (these runs only accelerated).
- 2160p stays refused on both editions (crash at start on this phone).
