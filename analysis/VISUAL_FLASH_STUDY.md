# The one-picture flash: HUD and particles gone or scrambled

2026-12-24. REDMAGIC 9 Pro, Adreno 750, Android 16, bundled Turnip 26.3.2, app 1.2.1-test1, 720p at 30 FPS, frame pacing off (the player's
setting), a test save. Nothing was committed or published.

## What it is

For one picture the HUD, smoke and particles are missing or scrambled, or large stray triangles cover the screen. The next picture is right.
Fast motion is not needed: most recordings are of a kart standing at the start. 21 of 21 flashes checked against the frame times came with a sudden
wait for the GPU (from about 0 to 12-66 ms).

Counted in screen recordings by a script that looks for four HUD areas leaving for 1-6 pictures and returning.

## Cause, as far as it is proven

The renderer records its Vulkan commands on two threads at once on this phone (`RecordingThreadCount`, vk_scheduler.cpp: 2 from 8 hardware threads).
The flash was seen only while both were in use:

| | flashes | seconds |
|---|---|---|
| Two threads, as the app runs today (9 standing, 1 driving) | 18 | 1011 |
| **One thread** (4 standing, 2 driving) | **0** | **840** |
| Two threads, `BB_ASYNC_SUBMIT=0` (makes it more frequent), five plain runs | 25 | 668 |
| The same without parallel recording (8 runs, by three different switches) | **0** | about 1395 |

The last comparison in the normal mode alternated: one thread 0, 0, two threads 7, one thread 0 (175 s each).

**Not proven:** which data the two threads disturb. Reading the code (cuts between draws, state set again after a cut, order of copies and fences,
barriers, locks in the driver) found no wrong line. Eight times as many cuts did not give clearly more flashes (6 in 175 s; 0 in 175 s in the normal mode).
So the change below avoids the condition; it does not repair the two-thread recording.

## Tried and dropped

- Not the cause, flashes stayed: late copies, the draw pipeline, page tracking shortcuts, memo and constant ring, the driver's binning, flushes and tiling, the CPU
  emulator's memory order (one early 0 did not hold on repetition).
- Prepared draws using wrong vertex addresses: a fix was built and dropped, never installed. The renderer's own counter found 0 differences in 8.2 million draws
  while flashes happened, and without preparation threads there were 8 flashes. Yet three runs with the preparation switch off had 0; unexplained, perhaps timing.
- Fences written only when the GPU has finished (`BB_HONEST_LABELS=1`): 0 in one run of 175 s; not repeated.

## Change

`port/app/Game.java` sets `BB_VK_RECORD_THREADS=1` for the game; a start word can still override it. The renderer library and the driver are unchanged.

Cost, 175 s standing: mean 33.33 ms with one thread (three runs), 33.38 ms with two; pictures over 40 ms: 1, 1, 3 against 18.
Driving, 120 s: 33.33 and 33.33 against 33.37 ms; over 40 ms: 7 and 1 against 11.

## Limits

- The table was measured by giving 1.2.1-test1 the same setting at start. For the app built with the change, see below.
- Not measured: 45 and 60 FPS, higher resolutions, the European edition, other tracks, a whole race, other phones. One thread may cost speed there.
- Driving was scripted: turns, hops, bumping into walls. Not a skilled player's drifting and boosts.
- One run with `BB_ASYNC_SUBMIT=0` ended with "Device lost" (code 23). A link with the flash is possible, not shown.
- Surface temperature reached 52.1 C once (13:50, during a CPU load test); the watcher stopped the game. For about 25 minutes from 15:08 the watcher had
  died; readings before and after each recording then were at most 50.9 C.

## The app with the change, installed (1.2.1-test2, code 27)

Installed as an update at 19:27 the same day. The 29 app files readable over adb (without logs, recordings and test data) were the same before and after. The log shows
one recording thread without any start word.

| run | flashes | seconds | mean picture time (120 s) |
|---|---|---|---|
| standing | 0 | 175 | 33.33 ms, 1 over 40 ms |
| driving | 0 | 70 | 36.55 ms |
| standing, two threads set by a start word | 0 | 175 | 38.55 ms |
| standing | 0 | 174 | 68.29 ms |
| driving | 0 | 68 | 77.99 ms |

**Only the first run counts.** The battery was at 1% when looked at afterwards, and from the second run on the phone held the GPU at 231 MHz (770 before) and the processor lower
as well. The two-thread run slowed down too, so the change is not the reason; it also showed no flash, so these runs cannot tell the settings apart.
Repeated with a charged battery, next section. Highest surface temperature 48.9 C.

## Repeated with a charged battery (same evening, 22:23 to 22:56)

Same installed app, battery 98 % at the start and 89 % at the end, runs alternated, own test save. Times are taken over 170 s (standing) and 95 s (driving) of each run.

| run | recording threads | flashes | seconds | mean picture time | over 40 ms |
|---|---|---|---|---|---|
| standing | 1 (as installed) | 0 | 175 | 33.35 ms | 12 |
| driving | 1 (as installed) | 0 | 70 | 33.35 ms | 3 |
| standing | 2 (start word) | **13** | 175 | 33.51 ms | 45 |
| driving | 2 (start word) | 0 | 70 | 33.50 ms | 15 |
| standing | 1 (as installed) | 0 | 175 | 33.33 ms | 7 |
| driving | 1 (as installed) | 0 | 70 | 33.33 ms | 2 |

- Two of the 13 flashes were looked at as pictures: the HUD (map, places, lap) is gone or damaged for one picture and back in the next.
- The driving run with two threads showed no flash in its 70 s, so the driving runs alone do not tell the settings apart; the standing runs do.
- All valid runs at normal speed together: one thread 0 flashes in 1505 s, two threads 31 in 1256 s.
- Highest surface temperature 47.7 C. 28 app files (settings, controls, boot data, readable save files) had the same hashes as before; the save data files themselves
  cannot be read over adb and were not compared.
