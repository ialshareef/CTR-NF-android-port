# Performance monitoring (BB_PERF)

Everything here is off unless `BB_PERF=1` is in the game's mode words. Without it, the game, the app and the
GPU library behave exactly as before (the Vulkan wrappers are not installed, no thread is started).

## Start a monitored session
```
adb shell am start -n dev.ctrnf.testapp/.MainActivity --es mode "'game BB_PERF=1 BB_PERF_NAME=race10 BB_BREADCRUMBS=0'"
```
| Word | Effect |
|---|---|
| `BB_PERF=1` | turns the monitor on: Vulkan counters in the game (one `Perf\|` line a second), frame log, app sampler, overlay |
| `BB_PERF_NAME=x` | session folder name suffix (default `session`) |
| `BB_PERF_INTERVAL_MS=n` | app sampler period (default 1000, minimum 200) |
| `BB_PERF_OVERLAY=0` | no panel on screen (data is still recorded) |
| `BB_FRAME_LOG=path` | frame log elsewhere than the session folder |

## Overlay
Top centre, semi-transparent, drawn by the app's UI thread once a second (no Vulkan work).
- Drag: move. Tap: short / detailed. Double tap: hide to a "perf" tag (tap to show). Long press: text size.
- By adb (monitored sessions; a broadcast does not pause the game, unlike `am start`):
  `adb shell am broadcast -a dev.ctrnf.testapp.COMMAND --es command "overlay detail"` (`on`, `off`, `short`, `detail`),
  `--es command "shot"` (screenshot now), `--es command "press cross"` (buttons; `press ms=120 down` for a short press),
  `--es command "'pad cross lx=0'"` (held pad state with the analog sticks: see `drive.sh`).

## Session files
`/sdcard/Android/data/dev.ctrnf.testapp/files/perf/<yyyyMMdd-HHmmss>-<name>/`

| File | Contents |
|---|---|
| `performance.csv` | one row per sample: FPS and frame times of that second, CPU MHz per core, game CPU %, busiest threads, GPU busy, memory, Vulkan counters, thermal status, battery |
| `frame_times.csv` | one row per flip, written by the game (`BB_FRAME_LOG`) from a writer thread |
| `thermal.csv` | thermal status, headroom, every readable thermal zone under its raw name, battery |
| `gpu_events.csv` | per-second `Perf\|` counters, scenes, FPS drops, device lost, wait timeouts, screenshots |
| `vulkan_errors.log` | error, critical and device-lost lines from the game log |
| `session_info.json` | device, Android, mode words, source of every value (or why it is N/A) |
| `summary.md` | written every 30 s and at the end |
| `screenshots/` | PixelCopy of the game surface, when it works: every 20 s, on scene change, FPS drop, device lost, `shot`. On this port it does not: the game's frames are on a child SurfaceControl layer (bbpresent), so PixelCopy has no data; then each request is a line `t_s,reason` in `screenshots/requests.txt`, and `adb-monitor.sh` takes it with `adb screencap` (an app cannot capture the screen without MediaProjection, which needs the user's consent) |

Copy to the PC: `bash tests/perf/pull-session.sh OUT_DIR [name-part]`.

## External monitor (PC, adb, no root)
`bash tests/perf/adb-monitor.sh OUT_DIR SECONDS [INTERVAL_S=2] [SCREEN_EVERY_S=20]` — probes each source first
(`probe.txt`, with the thermal HAL's throttling thresholds), then writes `device.csv` (device wall time, thermal
status, battery, the thermal HAL's typed CPU / GPU / skin temperatures, CPU kHz, KGSL gpubusy, game RSS and CPU
ticks), raw dumpsys output every 30 s in `dumps/`, and `screens/` (every SCREEN_EVERY_S, plus `<ms>-req-<reason>.png`
for each request the app wrote in `screenshots/requests.txt`).

Temperatures named CPU or GPU: only `hal_cpu_max_c` / `hal_gpu_max_c` here, because the thermal HAL itself types
those sensors (type 0 CPU, 1 GPU; `dumpsys thermalservice`, readable by the adb shell, not by the app). In the app,
zones keep their raw names (`cpu-*`, `gpuss-*`, ...); `kgsl_temp_c` is the GPU driver's own `temp` file.

## Notes
- `Perf|` `presents` is 0 on this port: frames leave through the AHardwareBuffer swapchain to the app over a socket,
  not `vkQueuePresentKHR`. The frame count is `frame=` (the presenter's frame number).
- FPS per sample = frames / sum of their frame times (the frame log is written in one-second batches, so frames per
  wall-clock second would jump between 0 and 2 s worth).
- Thermal zones reading -273 C (no valid value) are N/A. Some zones are not temperatures (`vbat` volts, `ibat`,
  `*-bcl-lvl*` battery current limit levels, `socd`): their raw value is kept as it is.

## Test runs on the phone (PC side, adb)
Run from the folder that should receive the files; `ADB` from the environment. They need the user's own game
files already set up in the app (none are in this repository).
- `race.sh NAME SECONDS [WORDS...]`: start the game, go to a Single Race on Crash Cove by the known menu path, leave
  it running SECONDS, stop the game. Thermal gates: starts only at system thermal status 0 (optionally after the
  HAL skin sensor is under `COOL_SKIN` C), stops early at status 2 or more or skin `SKIN_STOP` C (default 55, under
  the HAL's own 56.5 C threshold on the test phone). With `BB_PERF=1` in the words, `adb-monitor.sh` runs alongside.
- `overhead.sh`: three baseline / monitored pairs of 120 s races, for the cost of the monitor.
- `drive.sh NAME [WORDS...]`: start a race as `race.sh` does, then drive with held pad states (`pad` command, by
  broadcast): steps "SECONDS WORDS" from `DRIVE_STEPS` or the default (accelerate, full left, full right, brake),
  a screenshot inside each step. Same thermal gates; stops if the phone is locked or the app is not in front.
  Verified on the phone: cross accelerates, square brakes, `lx=0` / `lx=255` steer left / right.
- `thermal.sh`: tests B (5 min), C (10 min), D (20 min), monitored, each from skin under 40 C.

## GPU and CPU clocks around late frames (`gpu-clock/`)
Uses Android's own `perfetto` as the shell user: no root, nothing installed. The kgsl events are not readable by the
shell, but `power/gpu_frequency`, `power/cpu_frequency` and `sched_switch` are. Needs Python 3 only.
1. During a `BB_PERF=1` race: `adb shell perfetto --txt -c - -o /data/misc/perfetto-traces/x.pftrace < trace.cfg` (130 s,
   about 300 MB), then `adb pull` it and remove it from the phone.
2. `python3 extract.py x.pftrace x.pkl`
3. `python3 align.py x.pkl frame_times.csv STARTED` (`STARTED`: `started` of `session_info.json` as epoch seconds). The
   `shadPS4:Present` row gives the frame log's offset in ms (0.3 ms bins); a good match is above 0.9.
4. `python3 drops.py NAME x.pkl frame_times.csv STARTED OFFSET_S` (late frames against sudden GPU clock drops) and
   `python3 late.py x.pkl frame_times.csv STARTED OFFSET_S` (clocks and scheduling, late against normal frames).
