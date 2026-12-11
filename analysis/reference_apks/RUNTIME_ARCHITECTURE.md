# Runtime Architecture of the Reference APK

Labels: **[F]** fact (read directly from shipped scripts, manifest or ELF), **[I]** inference, **[?]** unresolved.

## Diagram
```
┌──────────────────────── App process (com.brunosousaf.port.ctr, Java) ────────────────────────┐
│ MainActivity / CtrUi / SettingsPanel / TouchEditor / DriverManager / Diagnostics / PerfHud   │
│ GameImporter: SAF OPEN_DOCUMENT_TREE → copies dump → runs prepare-ctr.sh (CPython)  [F]       │
│ GameActivity: SurfaceView + TouchController + PadBridge + AudioBridge(AudioTrack)    [F]      │
│   libbbpresent.so (JNI) ◄── frames ── unix socket files/ctr/bbpresent.sock          [F]       │
│   PadBridge ──► writes files/ctr/pad.state                                           [F/I]    │
│   AudioBridge ◄── reads files/ctr/audio.fifo (PCM) → AudioTrack                      [F/I]    │
│   MenuKeyboard ◄── files/ctr/menu.state (port menu wants text)                       [F]      │
└──────────────┬──────────────────────────────────────────────────────────────────────────────┘
               │ ProcessBuilder("/system/bin/sh", "run-ctr.sh") with env CTR_BASE/GAME/OUT, BB_SCREEN_W/H [F]
┌──────────────▼──────────── Game process (exec, targetSdk 28 allows exec from app data) ──────┐
│ bb-probe  (OCTR loader + HLE runtime, ARM64)                                          [F]     │
│   maps out/boot-linked.bin (prepared eboot+libc+Fios2+NpToolkit2), import_names.txt,  [F]     │
│   content.bin, patches-*.bin, app0 = game folder                                              │
│   ├── libbbcpu.so: FEXCore JIT: guest x86-64 → ARM64; guest_cpu_set_gs (TLS),          [F]     │
│   │     guest_cpu_handle_fault, host thunks (guest → native runtime calls)                     │
│   ├── libbbgpu.so: shadPS4-derived PM4 → Vulkan, GCN → SPIR-V, shader prebuild         [F]     │
│   │     from recipe.zip, FSR1, ImGui port menu, ADPF hints                                     │
│   │     └── BB_VULKAN_DRIVER: bundled Turnip/PanVK, or system driver               [F]         │
│   └── libSDL3.so                                                                       [F]     │
└──────────────────────────────────────────────────────────────────────────────────────────────┘
GPU: Adreno via Turnip (KGSL) by default; stock Adreno driver measured "~3 FPS" by the author [F: script comment]
```

## Startup sequence
1. **[F]** MainActivity starts. **[I]** Runtime.java unpacks `assets/runtime.tar` to `files/ctr` when `runtime.version` changes.
2. **[F]** GameImporter: user picks the dump folder (SAF). The code checks `CUSA13795`/`CUSA14876`, `eboot.bin` and `param.sfo`, then runs `prepare-ctr.sh`.
3. **[F]** `prepare_android.py` runs OCTR's own scripts on the phone. The steps (in Portuguese in the UI) are `game_check.py` → `prepare.py` → `link_libc.py` → `link_modules.py` (libc, Fios2, NpToolkit2) → `gen_import_names.py` (aerolib) → `content_profile.py` → `gcn_shaders.py` → `online_playlist.py`. It then makes patch files for 180/360/480/720/1080p × (unlock/locked) × (offline/online) × (16:9 / 21:9) through `patches.py` and `widescreen.py`.
4. **[F]** GameActivity runs `run-ctr.sh`, which:
   - sets `BB_*` env (`GUEST_IN_PLACE=0`, `UFFD=0`, `PREUPLOAD=1`, `COPY_GPU_BUFFERS=1`, `VK_RECORD_THREADS=1`, `VBLANK_HZ`);
   - picks the patch file;
   - sets up the shader recipe;
   - picks the Vulkan driver from `/sys/class/kgsl/kgsl-3d0/gpu_model`;
   - optionally sets up online through Python;
   - finally `exec bb-probe`.
5. **[F]** bb-probe loads the image and enters the guest through libbbcpu. libbbgpu creates Vulkan on the chosen driver and presents through the socket.

## Subsystems
| Subsystem | Where | Status |
|---|---|---|
| Game launch | GameActivity → run-ctr.sh → bb-probe | [F] |
| Game file selection | GameImporter (SAF) | [F] |
| File verification | game_check.py + Java checks (CUSA ids, SHA-256 MessageDigest) | [F] scripts; [?] what Java hashes (possibly Integrity self-check) |
| Library loading | `LD_LIBRARY_PATH=files/ctr/bionic/lib`; drivers by path | [F] |
| Graphics settings | `bbport.ini` (default render 480p, output 1280×720, FSR1, 60 FPS patch, fps_limit 60) | [F] |
| Vulkan instance | libbbgpu, `bb_vk_get_instance_proc_addr` | [F] symbol; [I] details |
| Shader compilation | Prebuild from `recipe-android.zip` + `recipe.zip` into `user/` | [F] |
| Memory management | OCTR runtime_memory, with `BB_GUEST_IN_PLACE=0`, `BB_UFFD=0`, `BB_DMEM_MB` env exists | [F] env; [?] how the VA-range risk was solved |
| Threads | FEXCore per-guest-thread state (`guest_cpu_thread_stack/end`); `BB_VK_RECORD_THREADS=1` | [F] |
| Touch input | TouchController/TouchEditor → pad.state | [F] class + file; [I] format |
| Gamepad | PadBridge (KeyEvent/MotionEvent) → pad.state; `BB_ANDROID_INPUT=1` | [F]/[I] |
| Audio | bb-probe → `audio.fifo` → AudioBridge → AudioTrack | [F] names; [I] format |
| Saves | `--user files/ctr/user` (OCTR savedata) | [F] |

## Measured data in the author's comments (author's claims, not verified by us)
- S25 Ultra (Adreno 830) at 525 MHz: 32–40 → 34–48 FPS after limiting the Vulkan recording threads to 1. Render-pass breaks dropped from 500/s to 110/s.
- The stock Adreno driver gave ~3 FPS, so Turnip is the default.
- Snapdragon 865: Mesa 26.3 builds lose the device; Turnip 25.3 R11 works.
