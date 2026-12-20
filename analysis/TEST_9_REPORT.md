# Test 9: extended session (2026-12-17)

**Classification: a low-load stability and memory test. It is NOT a gameplay performance test, and Test 9 gameplay validation has NOT passed.**

- The kart was driven by automated pad commands.
- It never drove a normal race. It spent the session against walls, facing the wrong way, or off the track behind posts.
- The race clock reached its 9:59:99 limit, and the kart was still on lap 1 of 3, in 8th place, at the end.
- So the measurements describe an idle-to-moderate scene load over 30 minutes, not racing.

Arabic: [TEST_9_REPORT_AR.md](TEST_9_REPORT_AR.md).

## Setup
- **App:** the export test APK `d8cc4aea…` (same signer as the candidate). Its GPU library is the candidate's (`65915923…`, build ID `7048aec3…`).
- **Source:** `game_source=folder`, `Download/CTR-EU`.
- **Unchanged:** settings (EU, 1080p preset as configured, mods off), Balance mode, no 60 FPS, no driver change.
- **Course:** Local Arcade, Single Race, Crash Cove.
- **Logging:** `BB_PERF=1`.
- **Thermal:** a separate guard kills the game at a skin temperature of 52.0 °C, checked every 5 s.
- **Timeline:** session start 02:20:02 (skin 25.9 °C), race start about 02:22:10, stop 02:52:10. That is 30 min in the race; the session ended by the planned time limit, not by the thermal stop.

## Measurement problems, stated plainly
1. **02:22–02:25, part 1:** the monitor read the memory of the launcher's Java process (about 200 MB), not the game.
   - The game runs in its own process, `liboctr.so`, at about 2.8 GB.
   - From 02:25 the monitor was replaced to track `liboctr.so` (pid 26331). The game process kept running throughout, with the same pid.
   - The FPS figures for part 1 come from the game's own log, so they are valid.
2. **No phase of normal driving exists.** The replacement monitor added reverse moves, but the kart still never got back on course (see the screenshots).
   - Normal driving could not be resumed in this session, which had already ended.
   - A new session was not started, as instructed.
3. **Open files:** `fds=0` means the game process's fd table could not be read (permission). Open files are **not measured**.
4. **The thermal guard kept running after the session.**
   - From 03:01 it logged empty readings (the phone was no longer readable over adb).
   - It exited with code 4 at 15:24.
   - This does not affect the session: every reading during the session (02:20–02:52) is valid.

## Results, by phase (one sample a minute, from the game's `Frame stats`)
The GPU figure is the game log's "GPU ticks" share.

| Phase | Minutes | What was on screen | Mean FPS | Lowest FPS | Worst frame | GPU ticks (mean) | Highest skin temperature |
|---|---|---|---|---|---|---|---|
| A, stationary or blocked | 1–17, 24–29 (21 samples from the game process, plus part 1) | Kart against walls or behind posts; low scene load | 30.0 | 29.6 | 59.4 ms | 0.9 % | 45.7 °C |
| B, moving off course | 18–23 (6 samples) | Kart turned around ("WRONG WAY") facing a heavier view | 24.7 | 23.4 | 50.8 ms | 65.4 % | 47.2 °C |

- Phase B shows the GPU-bound behaviour already known at 1080p, but it is not a racing measurement.
- **Highest skin temperature:** 47.2 °C at minute 23, then it fell to 41.5 °C at the end. The 52 °C stop was not reached.
- **Game memory (RSS of `liboctr.so`):** 2771–2775 MB from minute 3 to minute 29. No growth.
- **Crashes:** none.
  - No `Host fault`, and no `Recent submissions` dump.
  - The exit code 137 is the planned kill at the end of the session.
  - The game reported no device-lost events.
- **Slow GPU waits ("Slow prepare", above 20 ms):** 8,428 of them, mean 29.6 ms, longest 82.9 ms, 8 above 50 ms.
  - None exceeded the 200 ms dump threshold, so the diagnostic described in [GPU_DIAGNOSTIC_CRASH.md](GPU_DIAGNOSTIC_CRASH.md) was never triggered.
- **Folder reading (broker):**
  - the game folder index had 719 entries;
  - startup: 1 open at 30.0 ms;
  - over the session: 80 opens, mean 16.09 ms, slowest 35.38 ms.
- **Missing files:** only `update3.pak` and `update_hub3.pak`. Both are optional and missing on every run. No required file was missing.

## What this does and does not show
- **Shows:** the folder source, the broker and the game stayed up for 30 minutes in a race scene, with flat memory, no crash, no device loss, and the skin temperature below 52 °C.
- **Does not show:** racing frame rates, frame times under real gameplay, or thermal behaviour under a full racing load. **Test 9 gameplay validation remains open.**
- It needs a user-driven (or properly steered) race session, after full cooling, as a separate approved test.

## Evidence
All files are in [tests/results/2026-12-17-device/](../tests/results/2026-12-17-device/).
- `test9-samples.log`: both monitor parts, with the replacement noted in the log.
- `test9-thermal.log`
- `test9-game.log`: the full game log, 6.6 MB.
- `test9-start.png` and `test9-t5m.png` through `test9-t25m.png`

All logs were kept unchanged.
