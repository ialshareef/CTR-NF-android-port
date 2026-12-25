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

## Addendum (same day): stutters at 30 FPS
Three more 3-minute races at the default (720p Performance, 30 FPS), same setup.
- `sites720`: with the fault-site diagnostic `BB_FAULT_SITES=1 BB_SLOW_ITEMS=1`.
- `uffd720`: with `BB_UFFD=1`, which turned out to be the same as the default (see 3).

**1. What reaches the screen** (the game's own "Frame pacing" lines, 32 windows of 5 s each):

| Run | Late frames (over 1.5× the median) | Worst window p99 |
|---|---|---|
| base720 | 9 | 55.9 ms |
| sites720 | 6 | 48.7 ms |
| uffd720 | 6 | 57.3 ms |

- That is about one late frame every 20–25 s, each a single frame of about 50 ms (one missed refresh).
- Median 33.33 ms, spread usually 0.4–3 ms.
- The 45–1300 ms "frames" in `frame_times.csv` are times on the GPU command thread. Buffering hides most of them.

**2. Two causes of the long GPU-thread frames:**
- **A — GPU waits, most of the on-screen hitches.**
  - Two or three frames in a row wait 30–50 ms for the GPU, about every 15–30 s.
  - The GPU thread spends 20–80 ms of kernel time in the first of them.
  - The per-second GPU clock does not drop at those moments (578–720 MHz, as around them).
- **B — slow memory protection.**
  - Write tracking re-protects guest pages with `mprotect`. In the bad frames 16–32 calls take 36–163 ms, about
    2 ms each instead of microseconds, so the kernel's memory-map lock is contended.
  - The fault handlers then spend 60–260 ms (`page_manager.cpp` signal path → `Rasterizer::OnWriteFault`).
  - About 86 write faults/s, steady, mostly from one game function (+0x1472624, called from +0x3dc7dd) writing
    one GPU-visible region.

**3. Fix tried:** userfaultfd write protection (`BB_UFFD=1`, already in the code). It changes protection without
splitting memory areas.
- This phone's kernel refuses it (`uffdio_api call failed: Invalid argument`), and the app falls back to signals.
  So the run is another baseline.
- **Not usable on this phone; nothing changed.**

**4. Status:**
- **No fix found that can be measured on this phone without root.** Both causes are inside the kernel and driver
  (kernel time, lock contention), and kernel profiling (`simpleperf`, perf events) is refused from adb on this phone.
- The stutters are already rare and short at 30 FPS.
- Possible next steps, each needing its own measurement:
  - fewer re-protects for the region that +0x1472624 writes (for example, leave a region that is rewritten every
    frame unprotected and upload it each frame instead);
  - reducing kernel work on the GPU thread in the type-A frames, once something can attribute that kernel time.

## Addendum: the "60 FPS (480p)" preset (0.9.5-beta test build)
**What changed**
- `port/app/Mods.java`: new graphics preset `fps60`.
  - Selects 480p and turns motion blur off.
  - Lifts the 30 FPS limit with the same two values as the fps60 mod (`patch_60fps=1`, `BB_VBLANK_HZ=480`), so the
    preset and the mod never conflict.
  - The limit is lifted only on the USA edition with the 480p file available (`Mods.fps60Problem`). Otherwise the
    game keeps 30 FPS and the log says why.
- `port/app/Launcher.java`: the option sits under Graphics, just above Custom.
  - Its label warns about heat and possible GPU errors.
  - It is greyed out on the European edition.
  - The "Now:" line and the Play page show "60 FPS" when it applies.
- `tests/launcher/ModTextTest.java`: 7 new checks (25/0). `tools/i18n`: catalog regenerated.
- **Defaults unchanged:** 720p Performance at 30 FPS stays the default; the user's choice was not changed.

**Phone results (USA, test save, Balance, two 3-minute races with the preset itself)**
- `preset60b`: 59.34 FPS, 97% of seconds at 55 or more, p99 22.9 ms, GPU 94% at 902 MHz, skin +6.8 °C.
- `preset60`: **device lost** after about 2 minutes of racing (`GetRenderFrame: Assertion Failed`, game ended with
  code 23).
  - The GPU stuck on an ordinary indexed draw (vs 27d8ed17 / ps 0ca69979) that it had just finished several times.
    This is a GPU or driver hang, not a preset error: the settings were the same as `p60480`, which ran clean.
- **Stability at 480p/60:** 1 device loss in 5 races (about 13 minutes of racing), plus one 2-second GPU stall in
  `nofsr480`. At 30 FPS none has been seen in this phase or in the earlier 60-minute runs.
- **Recommendation:** keep the preset opt-in and labelled experimental. Do not make it a default. A longer
  stability study at 60 FPS is needed before calling it stable.

## Final smoke test before the planned 0.9.5-beta release: **device lost again; release not published**
- `stab1`, the preset in a 4-minute race (test save, Balance, cooled to 36 °C first): the game ended with code 23
  (`Device lost while waiting for a submission`) after about 3 minutes, at 56.7 FPS on average until then.
- The GPU stuck on another ordinary indexed draw (vs c92b968b / ps 146cf55d, 456 indices, in an 853×480 pass).
  It is a different site from the first loss (vs 27d8ed17 / ps 0ca69979), and neither appears in the earlier hang
  reports.
- **Tally at 480p / 60 FPS on this phone:** 2 device losses in 6 races (about 16 minutes of racing), plus one 2-second
  GPU stall. At 30 FPS: no loss in this phase (five races) nor in the earlier 60-minute runs.
- **Decision (user's instruction for this case):**
  - The 0.9.5-beta prerelease stays unpublished.
  - The preset code (commit 1670dda) is on `main` but in no released APK.
  - Defaults are unchanged.
  - The user's settings were restored and checked after the run.
- **Next:** find what makes the GPU hang under sustained 60 FPS load before any release that offers it. The hang
  sites change, which points to the driver or GPU under load rather than one shader.
  - Short, focused tests: 480p at 60 vs 480p at 30, to separate frame rate from resolution.
  - The same at a 45 FPS limit, to see whether it depends on load.
  - Turnip's own hang reports (`TU_DEBUG` options) or a newer Mesa release.

## GPU hang study, part 1 (short races, test save, Balance, each 4 minutes after cooling to 36 °C)
**Question:** do the device losses come from 480p itself, or from the higher frame rate and GPU load?

| Race | Setting | FPS | p99 frame | Device lost |
|---|---|---|---|---|
| r30_1 | 480p, 30 FPS (custom preset) | 30.00 | 36.0 ms | no |
| r30_2 | 480p, 30 FPS (custom preset) | 29.99 | 35.8 ms | no |
| r45_1 | 60 FPS preset, limit 45 (`BB_FPS_LIMIT=45`) | 44.68 | 29.7 ms | no |

- **Tally so far:**
  - 480p at 60 FPS: 2 losses in 6 races (about 16 minutes of racing).
  - 480p at 30 and 45 FPS: none in about 11 minutes.
  - 720p at 30 FPS: none in this phase or the earlier 60-minute runs.
- **Reading:** the 30 FPS data points to load (frame rate and GPU busy time), not to 480p rendering. At 30 FPS the GPU
  idles for most of each frame.
  - The sample is still small: with losses about once per 8 minutes at 60 FPS, 11 clean minutes are suggestive,
    not proof.
- **Long stalls are not a warning sign of a hang:**
  - Every race, at 30 and at 60 FPS, has 4–6 frames of 200–400 ms (plus one of 1.3 s and one of 2.0 s), with the
    GPU thread idle.
  - They occur at the same rate whether a loss follows or not, so they are something else (likely loading or
    scene changes) and are not counted as hangs.
- **Next experiment (queued):** 60 FPS with Turnip's concurrent binning turned off (`BB_ENV_TU_DEBUG=nocb`).
  - Concurrent binning lets this GPU generation bin the next render pass while drawing the current one. It is on by
    default in Turnip 26.3, and it is the driver feature most exposed to timing under full load.
  - If it removes the losses, the preset can turn it off for itself alone.
- The 45 FPS limit is a candidate middle step: 44.7 FPS steady, p99 29.7 ms, skin +4 °C.

## GPU hang study, part 2: concurrent binning off (`TU_DEBUG=nocb`, confirmed in the driver log)

| Race | FPS | Device lost | Note |
|---|---|---|---|
| nocb1 | 59.08 | no | skin 35.1 → 44.3 °C |
| nocb2 | 49.6 (15 s) | **yes, 15 s into the race** | GPU 294 MHz, 63% busy, skin 35 °C; stuck on a 3-vertex full-screen draw (vs 1e884e25 / ps e2fbfd6b) |
| nocb3 | 57.14 | no | skin 38.8 → 48.3 °C |

**Concurrent binning is ruled out:** turning it off did not stop the losses.

**The nocb2 loss also weakens the load-and-heat explanation:**
- It came 15 seconds in, on a cool phone, at a low GPU clock and 63% busy.
- What all three losses share is the 60 FPS mode itself, not a high load: the game's 60 FPS patch plus vblank at
  480 Hz.

**Totals:**

| Setting | Device losses |
|---|---|
| 60 FPS mode | 3 in 9 races (about 25 minutes) |
| 30 FPS at 480p | none in 2 races |
| 45 FPS limit (also vblank 480 Hz, 60 FPS patch) | none in 1 race |
| 720p at 30 FPS | none |

The three stuck draws are all different and ordinary (a 3-vertex full-screen pass; indexed draws of 456 and 1374
indices). This fits a synchronisation problem, such as a missing wait between frames or a buffer reused while the
GPU still reads it, that shows up when frames overlap more tightly. It does not fit one bad shader.

**Next experiment:** separate the two parts of the 60 FPS mode.
1. The 60 FPS patch with vblank at 60 Hz (frame limit 60, no 480 Hz ticks).
2. Vblank at 480 Hz with a 30 FPS limit and no patch.

Then the frames-in-flight and buffer-reuse paths in the GPU library for whichever part triggers it.

## GPU hang study, part 3: splitting the 60 FPS mode

**Two parts tested separately** (4-minute races, alternated):
- **A:** the game's 60 FPS patch with vblank at the normal 60 Hz.
- **B:** vblank at 480 Hz with a 30 FPS limit and no patch.

| Race | Setting | FPS (min) | p99 frame | Seconds < 55 FPS | Skin | Device lost |
|---|---|---|---|---|---|---|
| splitA1 | patch, vblank 60 Hz | 59.41 (52.6) | 23.1 ms | 2% | 42.1 → 50.8 °C | no |
| splitA2 | patch, vblank 60 Hz | 59.27 (40.2) | 23.9 ms | 1% | 42.1 → 51.2 °C | no |
| splitA3 | patch, vblank 60 Hz | 59.44 (54.8) | 22.0 ms | 0% | 42.3 → 52.0 °C | no |
| splitB1–3 | no patch, vblank 480 Hz, limit 30 | 30.00 / 29.99 / 30.00 | 34.8–35.9 ms | — | about +1 °C | no |
| vb60 | **preset as changed** (vblank 60 Hz), no overrides | 57.82 (42.9) | 27.3 ms | 14% | 42.5 → 52.2 °C, heat stop at 244 s | no |

**Change kept:** the preset now sets `BB_VBLANK_HZ=60` instead of 480 (`port/app/Mods.java`). The separate fps60 mod
still sets 480 and, when it is enabled too, wins.

| 60 FPS mode | Device losses | Frame rate held |
|---|---|---|
| vblank 480 Hz | 3 in 9 races | 97% of seconds at 55 FPS or more at best, 77% at worst |
| vblank 60 Hz | 0 in 4 races (about 14 minutes) | 98–100% in the split races, 86% in vb60 |

**How sure this is:** at the old rate (one loss per three races), four clean races happen by chance about one time
in five. The change is better on every measure so far, but it is not proof of stability.

**Heat is now the limit:**
- Races at 60 FPS raise the skin about 9–10 °C in under 4 minutes from 42 °C.
- vb60 reached the 52 °C stop. Play longer than about 4–5 minutes will throttle or overheat the phone.
- The warning in the preset's label stays.

**Not yet explained:** why 480 Hz vblank hangs the GPU when combined with 60 FPS. 480 Hz alone at 30 FPS ran clean.
It is likely to do with flips arriving on many more vblank ticks, at a different point relative to the GPU's work.

**Not tested:** real driving at 60 Hz vblank, the race clock (B3), the European edition.

## More races with the preset at vblank 60 Hz (3-minute races, 2026-12-22)

| Race | FPS (min) | p99 frame | Skin | Device lost |
|---|---|---|---|---|
| vb60_1 | 59.68 (55.3) | 21.4 ms | 39.4 → 47.4 °C | no |
| vb60_2 | 58.32 (17.7) | 27.9 ms | 43.8 → 50.7 °C | no |
| vb60_3–5 | 15–19 | 60–92 ms | flat | no; **invalid** |

**Why races 3–5 don't count:**
- The phone's battery had run down to 1%: USB charging could not keep up with 60 FPS load across the session.
- The system then capped the GPU at 231 MHz (out of 903), so these races do not test 60 FPS.
- They do show the game keeps running at a very low GPU clock (15–19 FPS) without a crash.

**Valid tally at vblank 60 Hz:**
- 0 device losses in 6 races, about 19 minutes of racing.
- At 480 Hz: 3 losses in 9 races.
- At the old rate, six clean races would happen by chance about one time in eleven.

**Still pending:**
1. More races on a charged phone.
2. Real driving.
3. The race clock at 60 FPS.

**Note for testers:** 60 FPS drains the battery faster than a USB charger refills it.

## Charged phone: four more races with the preset (vblank 60 Hz, 3 minutes each, battery 91% → 82%)

| Race | FPS (min) | Seconds < 55 FPS | p99 frame | GPU | Skin | Device lost |
|---|---|---|---|---|---|---|
| vbc1 | 58.30 (43.6) | 10% | 27.1 ms | 894 MHz | 41.7 → 48.7 °C | no |
| vbc2 | 59.71 (53.5) | 1% | 21.4 ms | 902 MHz | 42.0 → 48.4 °C | no |
| vbc3 | 59.33 (11.9, one second) | 1% | 22.4 ms | 903 MHz | 42.4 → 49.3 °C | no |
| vbc4 | 59.44 (53.0) | 1% | 22.7 ms | 903 MHz | 42.4 → 49.6 °C | no |

**Tally at vblank 60 Hz:**
- **0 device losses in 10 valid races**, about 30 minutes of racing.
- At 480 Hz: 3 in 9 races.
- At the old rate, ten clean races would happen by chance less than 2 times in 100. The 60 Hz change very likely
  removes the hang.
- It is not proven for long sessions: no race ran longer than 4 minutes, and heat stops longer play.

**Frame rate:** 58.3–59.7 FPS on average, with 1–10% of seconds below 55 FPS.

**vbc3's low second is not a GPU stall:**
- Its worst frame was 3.7 s. The log shows the app being paused and resumed (`A| paused` / `A| continued`) at that
  moment, so this was Android briefly taking focus away; the game waits while paused.
- The earlier 1.3 s (base720, 30 FPS) and 2.0 s (nofsr480) freezes fall on the same kind of extra pause.
- Every run has one pause at its start; vbc3, base720 and nofsr480 have a second one.
- Multi-second freezes in these test runs are therefore pauses, not GPU problems.

**Heat:** about +7 °C per 2.6 minutes of racing. A session from a cool phone reaches the 52 °C stop in roughly
4–5 minutes.

**Still not tested:**
1. Real driving.
2. The race clock at 60 FPS.
3. The European edition (the preset is greyed out there).

## 30 FPS frame pacing: "hot pages" tried, not kept (2026-12-22)

**Idea:**
- Cause B of the 30 FPS stutters is write tracking: protection faults plus slow `mprotect` calls.
- The GPU library already has an opt-in fix, `BB_HOT_PAGES=1` (`region_manager.h`), and it is in the shipped
  library.
- After 2 write faults a page stays writable and is uploaded on each use; the set is rebuilt every 20 s.
- It is off by default because in another game the set grew to 56 MB.

**Test:** 4 races of 3 minutes, alternated, on the user's setting (Performance, 720p, 30 FPS), test save, battery
83% → 78%.

| Race | Hot pages | Write faults/s | Hot pages held | Late frames on screen | p99 frame | Stalls > 40 ms |
|---|---|---|---|---|---|---|
| base_1 | off | 60 | 0 | 22 | 38.6 ms | 70 |
| hot_1 | on | 27 | 15–51 | 9 | 35.5 ms | 43 |
| base_2 | off | 62 | 0 | 6 | 35.5 ms | 33 |
| hot_2 | on | 29 | 21–78 | 16 | 37.1 ms | 68 |

**Result:**
- **It works as designed:** write faults are halved, and the set stays small (under 80 pages, about 0.3 MB). Upload
  cost does not change measurably: stage A 9.8–10.0 ms per frame against 9.3–10.4, and GPU busy 78–79% in both.
- **Pacing does not improve measurably.** Late frames vary more between identical races (6 to 22) than between the
  settings.
- Write faults are therefore not what drives the on-screen hitches at 30 FPS.
- **Not kept: no change to the app.**

**What this leaves:**
- Cause A, GPU waits with 20–80 ms of kernel time.
- The large race-to-race variation, which suggests something outside the game, such as the phone's scheduler,
  background work or GPU clock changes.
- **Next step:** record the GPU clock and the CPU core frequencies around each late frame, to see whether the hitches
  line up with frequency changes. This is measurement only and needs no root.

## 30 FPS frame pacing: clocks around late frames (2026-12-22)

**Method:** Android's own Perfetto tracer over adb, no root. It records every GPU and CPU clock change and every thread
switch for 130 s of a race. The game's frame log was lined up with it to 0.3 ms (94–100% of irregular frames match a
wake-up of the present thread). Performance 720p, 30 FPS, test save. Scripts: `tests/perf/gpu-clock/`.

**Runs:** 5 races, 3 valid. In clk_1 and clk_3 the phone was switched to another app, so they have no usable race data.

| Race | Sudden GPU clock drops | Late frames with a GPU wait | of them in a drop window | Late frames on screen | FPS |
|---|---|---|---|---|---|
| clk_2 | 4 | 18 | 18 | 3 | 29.93 |
| ns_1 (no screenshots) | 7 | 37 | 35 | 8 | 29.90 |
| ns_2 (no screenshots) | 0 | 0 | 0 | 0 | 30.00 |

- Late: 38 ms or more in the game's frame log. Drop window: 80 ms before to 320 ms after a drop; together 1–2% of the
  frames. On screen: over 1.5 times the median, from the app's "Frame pacing" lines.

**Result: the visible stutter comes with sudden GPU clock drops.**
- Normally the clock moves one step at a time (about 1,090 such changes in the three races), even when going idle.
- 11 times it fell from 629–903 MHz straight to 310 MHz in the middle of a race, then took 80–320 ms to climb back.
- Each drop came with 3–6 late frames in a row. 53 of the 55 GPU-wait late frames and 20 of the 23 frames of 50 ms or
  more are in these windows.
- The race without a drop had no GPU-wait late frame, and none late on screen.

**What it is not:**
- **CPU clocks or scheduling:** CPU speed, game CPU time and time waiting for a core are about the same in late and
  normal frames. No CPU frequency limit was changed during the races.
- **The test tool's screenshots:** suspected, because in clk_2 the drops were near them. ns_1 had none and 7 drops.
- **Heat:** skin 34–40 °C, thermal status 0. The changes are made by an ordinary kernel worker, as the normal ones are.

**Not settled: what starts it.**
- The first long GPU wait begins 2–106 ms *before* the recorded drop, in all 11 cases. So a stall probably comes first,
  the kernel's clock control reacts by dropping the clock, and the slow climb turns one stall into 3–6 late frames.
- The events that would show the stall itself (kgsl) need root.

**Other late frames:** 116 more were 38 ms or more with no GPU wait and no clock drop. ns_2 had 50
of these and still showed no late frame on screen.

**Limits:** three races on one track, with the kart standing at the start; the tracer itself takes some CPU.

**Next step:** ask the GPU driver for a minimum clock while the game runs (a per-app performance constraint in the
kgsl interface; whether this phone accepts it without root is untested). Compare drops, late frames and heat in short
races. It would raise GPU power use, so it must stay off by default until measured.

## 30 FPS frame pacing: asking the driver for a higher clock (2026-12-22)

**Method:** a test copy of Turnip 26.3.2 with a switch that is off by default (`TU_KGSL_CLOCK_BOOST`). It uses the kernel's
own per-app power request; no root and no system change. 150 s races, Performance 720p, 30 FPS, test save, same tracer.
This kernel accepts only "minimum" and "maximum": a floor in between (such as 50%) is refused with `Invalid argument`.

| Race | Request | Sudden drops | GPU-wait late frames | Mean GPU clock | Skin | Battery current |
|---|---|---|---|---|---|---|
| clk_2 | none | 4 | 18 | 684 MHz | 33.8 → 35.9 °C | −483 mA |
| ns_1 | none | 7 | 37 | 689 MHz | 36.5 → 38.2 °C | −500 mA |
| ns_2 | none | 0 | 0 | – | 39.6 → 39.8 °C | −449 mA |
| on_1 | refused by the kernel, so none | 1 | 3 | 646 MHz | 36.9 → 38.3 °C | −436 mA |
| ctl_1 | none (logging only) | 6 | 24 | 681 MHz | 39.6 → 40.5 °C | −482 mA |
| ctl_2 | none (logging only) | 1 | 2 | 615 MHz | 40.7 → 40.9 °C | −401 mA |
| boost_1 | highest for 300 ms when work is over 35 ms old | 8 | 16 | 704 MHz | 40.8 → 42.1 °C | −509 mA |
| boost_2 | the same | 0 | 1 | 607 MHz | 40.4 → 39.9 °C | −394 mA |
| max_1 | highest all the time | 0 | 0 | 903 MHz | 41.0 → 42.1 °C | −540 mA |
| max_2 | highest all the time | 0 | 0 | 898 MHz | 41.1 → 42.1 °C | −543 mA |

**Result:**
- **Highest clock all the time removes the drops and every GPU-wait late frame** (2 of 2 races), for roughly 40–140 mA
  more battery current and about 1 °C in 2 minutes. Long sessions were not measured.
- **The short boost does not work:** one race had 8 drops, the most of all, and the other none. By the time work is
  35 ms old the drop is already under way.
- Races without any request vary from 0 to 7 drops, so a single race proves nothing either way.
- No device loss, thermal status 0 in every race.

**Status:** test build only; not in the app. A possible opt-in "steady GPU clock" switch needs a longer heat run first.

## European edition, same setup (2026-12-22): 2 GPU losses in 8 sessions

At 480p and vblank 60 Hz the European edition lost the GPU in 2 of 8 sessions, so the 10 clean USA races above are weaker
evidence of stability than they looked. A 30-against-60 driving comparison also showed the kart falling behind after wall
contact. The corrections OCTR has for more than 30 FPS are not in the Android build for either edition.
Details: [EU_PARITY.md](EU_PARITY.md).

## GPU losses at 60 FPS: all recorded sessions compared (2026-12-23)

**Method:** recorded data and source code only; no new phone run. 42 recorded sessions (three unusable ones left out of the counts
below), the logs of the five sessions that lost the GPU, the emulator's Vulkan code and Turnip's kernel interface.

**The root cause is not proven.** What the data says:

| Question | Finding |
|---|---|
| How often | 5 losses in about 90 minutes of 60 FPS play (5,418 s after the first 35 s of each session): roughly one per 18 minutes, a rough figure from five events. None in 46 minutes at 30 FPS. |
| Heat | Thermal status 0 at every loss, skin 38–48 °C. Not a thermal shutdown. |
| Memory | 5–8.6 GB available and Vulkan memory level (1.2–2.3 GB) at every loss. Not memory pressure. |
| Picture output | The losses are in the game's own drawing. The presenter's streams (Mailbox) had nothing pending. |
| GPU load | 480p at 60 FPS keeps the GPU 92–95% busy at 880–903 MHz: no reserve. At 30 FPS: 74% at 540 MHz. |
| Just before | In 4 of 5 the log shows slow frames (27–68 ms) in the last second or so. Slow seconds are 10% of all 60 FPS play, so this is unlikely to be chance, but they may be the first sign of the fault and not its cause. |
| Against load alone | The fifth loss (`nocb2`) came after 30 s in a light scene at 310 MHz and 38 °C. |
| What was drawn | The draws that did not finish are ordinary ones and differ every time. No fault address was reported. |

**Two explanations remain:** a command that reads or writes something at the wrong moment, exposed when frames overlap tightly
(a synchronisation fault), or the GPU stopping during a sudden clock change. The present logs cannot tell them apart:
- Turnip opens its kernel context without `KGSL_CONTEXT_FAULT_INFO`, so a memory fault and a hang look the same.
- Turnip reports the device as lost at the first GPU reset. In earlier runs Qualcomm's driver went on after four.

**540p or 600p at 60 FPS: not recommended.** The GPU is already full at 480p; the estimates are about 57 and 53 FPS, with no reserve
and more heat. They would be less steady.

**A lower frame rate is the better balance.** One race capped at 45 FPS: 44.6 FPS, GPU 83% busy at 737 MHz, 45 °C, no loss. One race
proves nothing about losses: at one loss per 18 minutes, a 3-minute race is clean 85% of the time anyway. About 54 minutes
without a loss are needed to say with 95% confidence that it is rarer than now. Every rate above 30 FPS also keeps the known driving
difference ([EU_PARITY.md](EU_PARITY.md)).

**Proposed order, safest first (none of it is done):**
1. **A 45 FPS cap at 480p, by settings only** (`BB_FPS_LIMIT`, already in the library). No native change. Several races per edition with
   the test save, 52 °C stop. Offered in the app only if about 54 minutes stay clean.
2. **A diagnostic driver, test build only:** Turnip with `KGSL_CONTEXT_FAULT_INFO`, writing the kernel's fault report when the GPU is lost. It
   changes no drawing and decides between the two explanations. Whether this phone's kernel fills the report is unknown.
3. **Then the real fix:** the missing synchronisation if it is a memory fault; surviving a single reset (one lost frame, with a
   limit) if it is a hang. Both change native libraries and need their own approval.

Not proposed: asking for the highest GPU clock all the time (more heat, and changing clocks is ruled out for now). 30 FPS stays
the default and the recommended choice.

## 45 FPS cap at 480p, USA edition: no loss in 7 races (2026-12-23)

**Setup:** app 1.1.0-test9, the 60 FPS preset (480p, vblank 60 Hz) with `BB_FPS_LIMIT=45`, bundled Turnip, Balance mode, test save, Crash
Cove, kart left at the start while the others race. USB power. Settings and saves compared before and after: the same.

| Race | Measured | FPS (min second) | p99 frame | GPU | Skin | GPU lost |
|---|---|---|---|---|---|---|
| c45_1 | 158 s | 44.52 (38.6) | 32.8 ms | 747 MHz, 83.5% | 31.9 → 36.3 °C | no |
| c45_2 | 498 s | 44.90 (37.5) | 26.1 ms | 721 MHz, 82.1% | 37.0 → 43.8 °C | no |
| c45_3 | 498 s | 44.94 (38.3) | 25.8 ms | 715 MHz, 81.9% | 43.9 → 48.0 °C | no |
| c45_4 | 499 s | 44.90 (36.5) | 26.1 ms | 736 MHz, 82.4% | 44.5 → 49.9 °C | no |
| c45_5 | 498 s | 44.69 (39.9) | 31.4 ms | 733 MHz, 82.8% | 42.9 → 49.3 °C | no |
| c45_6 | 499 s | 44.77 (38.2) | 29.0 ms | 726 MHz, 82.7% | 42.5 → 49.2 °C | no |
| c45_7 | 499 s | 44.85 (41.0) | 26.9 ms | 726 MHz, 83.0% | 42.3 → 49.1 °C | no |

**Total:** 52 minutes of racing; 62 minutes counted as in the table above (everything after the first 35 s of a session). The drawing
load was the same at the start and the end of each session. Thermal status 0 throughout.

**What it shows**
- Steady: 44.5–44.9 FPS, and the GPU keeps a reserve of about 17%.
- Heat is the limit for long play: 49–50 °C after 9 minutes from a phone at 37–40 °C, 2–3 °C under the test's 52 °C stop. It was
  still rising slowly, so longer sessions may pass 52 °C.
- The battery fell from 100% to 73% in about 100 minutes, cooling breaks included, although on USB power.

**What it does not show**
- At one loss per 18 minutes (all 60 FPS sessions together) 62 clean minutes would happen by chance about 3 times in 100. But three of
  those five losses were with the old 480 Hz vblank. Against 60 FPS at vblank 60 Hz alone (2 losses in about 62 minutes) it is about
  14 in 100: a good sign, not proof.
- Both of those losses were in the **European** edition, which has not been run at 45 FPS. The USA edition had none at vblank 60 Hz even
  at 60 FPS.
- One track, kart standing still; real driving was not tested, nor the driving difference above 30 FPS.

**Next:** the European edition at the same cap. It lost the GPU about once per 9 minutes at 60 FPS, so about 27 clean minutes (three
races) would answer it with 95% confidence.

## 45 FPS cap at 480p, European edition: no loss in 3 races (2026-12-23)

Same setup as the USA races above, with the European edition, its own test save, and `patch_60fps=1` given by a test settings file (the
app itself left the patch out for this edition). Settings and saves compared before and after: the same.

| Race | Measured | FPS (min second) | p99 frame | GPU | Skin | GPU lost |
|---|---|---|---|---|---|---|
| e45_1 | 497 s | 44.91 (40.3) | 26.0 ms | 719 MHz, 81.9% | 41.4 → 48.0 °C | no |
| e45_2 | 498 s | 44.78 (39.5) | 28.9 ms | 729 MHz, 82.5% | 43.0 → 49.4 °C | no |
| e45_3 | 498 s | 44.89 (37.4) | 25.9 ms | 723 MHz, 82.4% | 43.2 → 49.5 °C | no |

- At 60 FPS this edition lost the GPU twice in about 18 minutes. 29 clean minutes at that rate would happen by chance about 4 times
  in 100. The rate at 60 FPS comes from two losses only, so it is itself uncertain.
- Both editions together: 10 races, 77 minutes of racing, no loss.

**Screen:** the phone's screen was fixed at 60 Hz (the system's refresh range was 60–60 Hz, read while a race ran). 45 frames do not
divide into 60 refreshes: they stay on screen for one or two refreshes in turn. The frame rates above are the game's, not a measure of
how even the motion looked. The presenter's frame pacing works only under 40 FPS, so it does not help here.

**In the app (1.1.0-test10):** a *Frame limit* choice of 30 (default), 45 (both editions) or 60 FPS (USA edition). With 45 the window asks
for a 90 Hz screen mode.

**Tried on the phone (2026-12-23, test10, USA edition, test save, one 3-minute race started with the app's own choice):** the option works
(45 FPS limit, 480p, no GPU loss), but the phone did **not** grant 90 Hz. The request reached Android (`mAppRequestBaseModeRefreshRate=90`),
yet the phone's own automatic refresh-rate control (`refresh_rate_mode=0`, `ScreenRefreshRateController_resultFps=60`) held the screen
at 60 Hz, also after a touch. SurfaceFlinger's present times in the race: of 190 intervals 120 were 17 ms and 70 were 33 ms, so motion is
uneven. The phone's settings also offer fixed 60, 90 and 120 Hz; the user then chose 90 Hz there:

| Screen | Refresh in the race | Time each frame stayed on screen |
|---|---|---|
| Auto | 60 Hz | 17 ms: 63%, 33 ms: 37% (190 intervals) |
| 90 Hz | 90 Hz, all three readings | **22 ms: 92%**, 11 ms: 3%, 33 ms or more: 5% (569 intervals in three samples) |

So with a 90 Hz screen motion is even. The app's text now says to choose 90 Hz when the phone stays at 60.

## European edition at 60 FPS with one recording thread: the GPU is still lost (2026-12-25)

**Question:** version 1.2.1 records the drawing on one thread instead of two, which ended the picture flashes. All earlier losses happened
with two. Did it end them too? **No.**

**Setup:** 1.2.1's code (test build 1.2.1-test2), 480p, vblank 60 Hz, bundled Turnip, own test save, Crash Cove, scripted driving. The 60 FPS
patch came from a test settings file: the app leaves it out for this edition.

| Session | Length | FPS in the race, average (lowest 5 s) | Skin at the end | GPU lost |
|---|---|---|---|---|
| 1 | 229 s | 58.5 (54.9) | 46.2 °C | no |
| 2 | 229 s | 58.2 (51.4) | 49.3 °C | no |
| 3 | 229 s | 59.4 (56.3) | 49.9 °C | no |
| 4 | 229 s | 59.1 (55.8) | 51.1 °C | no |
| 5 | 229 s | 59.2 (55.6) | 50.8 °C | no |
| 6 | 228 s | 59.7 (58.1) | 50.7 °C | no |
| 7 | 228 s | 59.9 (59.4) | 50.3 °C | no |
| 8 | 111 s | – | 42.2 °C | **yes, before the start lights** |
| 9 | 227 s | 59.4 (55.1) | 50.1 °C | no |

- Twelve were planned; the computer's session ended during the tenth, which is not counted.
- One loss in 32 minutes. With the eight sessions of 2026-12-22: **3 losses in 17 European sessions.**
- As before, the draw that did not finish is an ordinary one (vs 177b9712 / ps c6c84fa5, 174 indices), different from the earlier ones. No heat:
  42 °C.
- **It is not shown to be a European problem.** Both editions run the same code (analysis/EU_PARITY.md). USA had none in 10 races at these
  settings; 3 in 17 against 0 in 10 happens by chance about one time in four.
- The cause is still not known. The two explanations above remain; only the second recording thread is ruled out as the whole cause.
