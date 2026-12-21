# CTR port: 60 FPS on the phone — first device measurements (2026-12-21)

Phase goal: smoother gameplay, higher FPS, fewer glitches. This report covers priority 1 (the 30 FPS limit and
whether real 60 FPS is possible). It runs the phone tests B1/B2 that `CTR_60FPS_FEASIBILITY_INVESTIGATION.md`
planned and never ran.

## Setup
- **Phone:** REDMAGIC 9 Pro, Android 16, Turnip driver, CTR port 0.9.4-beta, USA 1.21.
  - Performance mode: Balance, set by the user and not changed. The mode value reads 0 from adb even in the game,
    so it could not be confirmed by reading.
- **Track and save:** Crash Cove, test save `trials/t1`. The kart waits at the start line while the AI racers
  race (`tests/perf/race.sh`).
  - This is lighter than driving yourself. Real races are likely a little slower than these numbers.
- **Length:** 3 minutes of race per run, analysed from the app's own monitor (`BB_PERF=1`).
  - Each run started after cooling to a skin temperature under 36–37 °C. Stop limit 52 °C (never reached).
- **Settings:** the graphics and mod settings were changed only for the run and restored afterwards, checked by
  SHA-256 every time. The user's saves, mods, drivers and game files were not touched.
- **Raw numbers:** `tests/results/2026-12-21-device/p60-race-summaries.txt`.

## Results

| Run | Settings | FPS avg | Seconds ≥ 55 FPS | Median / p99 frame | GPU clock, busy | Game CPU | Skin rise in 2.6 min |
|---|---|---|---|---|---|---|---|
| base720 | 720p Performance (user default), 30 cap | 29.85 | — | 33.3 / 37.5 ms | 693 MHz, 80% | 235% | +2.0 °C |
| p60720 | 720p + 60 FPS mod | **45.05** | 0% | 20.4 / 32.7 ms | 903 MHz (max), 98% | 330% | +6.7 °C |
| p60480 | 480p (custom) + 60 FPS mod | **59.26** | **97%** | 16.7 / 22.2 ms | 903 MHz (max), 94% | 359% | +6.9 °C |
| nofsr480 | as p60480, FSR 1 off (`BB_FSR3=0`) | 57.78 | 81% | 16.7 / 30.5 ms | 888 MHz, 88% | 336% | +5.3 °C |

- **Device loss:** none in any run.
- **Thermal status:** stayed 0 in every run.

## What this shows
1. **The 30 FPS limit is the game's own frame limit, and the 60 FPS mod lifts it.** Menus run at 60, as before.
2. **720p cannot hold 60 on this phone.**
   - The GPU sits at its highest clock (903 MHz) and is 98% busy at 45 FPS.
   - Frames alternate between about 17 and 33 ms: median 20.4 ms, 62% of frames over 20 ms. That pacing looks
     uneven.
3. **480p reaches real 60 FPS:** 59.3 FPS on average, 97% of seconds at 55 or more, median frame 16.7 ms.
   - It has almost no headroom: the GPU is still 94% busy at its highest clock.
4. **Heat is the real limit.**
   - Both 60 FPS runs warm the phone about 3.5 times faster than the 30 FPS default (+6.9 °C vs +2.0 °C in
     2.6 min; CPU zone 82 °C, GPU zone 70 °C at the end).
   - From a cool phone, the 52 °C stop limit would be reached in roughly 6–8 minutes of racing (estimate).
   - The phone's own throttling (from about 53 °C skin, earlier study) would then lower the clocks.
   - **Sustained 60 FPS is therefore not achievable on Balance today. Short sessions are.**
5. **The CPU is not the limit.**
   - At 480p/60 the busiest thread (GpuComm) uses 54–64% of a core.
   - The GPU command thread's real work stays about 7–9 µs per draw, about 1,200 draws per frame.
   - At 720p/60 GpuComm shows 97% of a core while it is blocked about 60% of its time waiting for the GPU.
     Turnip's wait sleeps in the kernel (`tu_knl_kgsl.cc`: WAITTIMESTAMP, condition variable). Why the thread
     still counts as busy is **not yet explained**; a thread sampler run failed to find the process.
6. **GPU time at 480p/60** (profiler on, which disturbs timing, so read these as shares only):
   - scene passes at 853×480: about 8 ms;
   - shadows (2048×8192 and 1024×1024): 1–2 ms;
   - compute: about 1.5 ms;
   - 1080p output passes: about 1.1 ms;
   - GPU idle between submissions: about 1–1.5 ms.
   - The profiler itself caused multi-second stalls late in that run, so its absolute numbers are not used.
7. **FSR 1 off** lowered GPU load (88% vs 94%) and heat (+5.3 vs +6.9 °C), but FPS was not better and the picture
   is blurrier. It is a single run, so the difference may be noise; the change is **not kept**.

## Graphical issues seen
- **None** in the screenshots of any run: no flicker, missing textures or artifacts at the start line.
  - 480p is visibly softer than 720p (expected).
- **Stutters:**
  - Rare long frames are the main pacing problem: 0.04–0.18% of frames over 50 ms.
  - Several are page-protection write faults on the GPU thread (57–121 ms; the log shows `protect` 61–114 ms in
    those frames).
  - One 2.0 s frame in `nofsr480` was a GPU-side wait: the GPU thread was on the CPU for only 7.6 ms. That is the
    same kind of natural long stall as known issue 4.

## Changes made
- **No change to the app or game code in this step.** Nothing was kept, because nothing yet beat the baseline
  without a cost.
- **Defaults untouched:** 720p Performance, the 30 FPS limit and the FEX cache are as they were.
- **Added:** this report and `tests/results/2026-12-21-device/p60-race-summaries.txt`.
- The temporary test runner and analysis script live outside the repo (scratch).

## Remaining limits and next steps (by expected impact)
1. **60 FPS (480p) as an opt-in preset.** It already works today with Settings → Graphics → Custom 480p plus the
   60 FPS mod. A one-tap preset with a heat warning is the cheapest user-visible gain. It needs the user's approval
   because it is a new option.
2. **Frame pacing at 30 FPS:** remove the write-fault stalls (57–121 ms) on the GPU thread, which cause most of
   the visible hitches. Investigate with the existing `BB_SLOW_ITEMS=1` / protect statistics.
3. **Lower GPU cost at 480p/60** to get headroom and less heat: the shadow-map size and the compute passes are the
   largest fixed costs after the scene. Each needs a check that the picture does not change.
4. **A 40 FPS mode on the 120 Hz screen** (three refreshes per frame, even pacing). 720p needs about 17.7 ms of
   GPU per frame at the highest clock, so 40 FPS would leave headroom. Not tried; needs present timing at 120 Hz.
5. **Explain the GpuComm CPU share while it waits** (power and heat).

## Tests
- **Done (device):** four 3-minute races (one 1-minute profiler run discarded), each with settings restored and
  verified by SHA-256.
- **Not done:**
  - a race with real driving;
  - a 10-minute 480p/60 heat run;
  - race-clock correctness at 60 (test B3 of the feasibility report);
  - the European edition at 60.
