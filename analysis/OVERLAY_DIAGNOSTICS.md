# Measurement panel: two graphs, free places, flash detection, GPU time

State on 2026-12-25: tested on a computer, and on one phone (REDMAGIC 9 Pro, Adreno 750, Turnip T30) with build 1.2.2-test1 in short sessions with a
test save, 720p, 30 FPS. The "times" view was added in 1.2.2-test2 and seen in a race
on the same phone: left and right corner, all readings and both lines, no control covered; a tap goes compact, times, one line and back. The Arabic
"times" view was seen on the title screen. In that build the number of compiled shaders could stand alone on a line; since then a reading without a
name stays beside the one it belongs to (1.2.2-test3, seen in a race on
the phone in all four corners).

## What each reading is

| Reading | Where it comes from | When there is none |
|---|---|---|
| FPS and ms lines | the game's own frame log, one value per frame; FPS = 1000 / ms, no averaging | a gap (pause, missing reading); the right edge stays empty while no frame arrives |
| GPU time | timestamps the GPU writes before and after every submission (`BB_GPU_TIME=1`) | N/A; never estimated |
| GPU wait | frame log: the presenter's wait for the GPU | N/A |
| CPU time | frame log: CPU time of the thread that turns the game's commands into Vulkan, not of the game's own threads | N/A |
| Shader compile | time inside the driver's pipeline creation, per second | N/A |
| Shown every, display delay | SurfaceFlinger's present fences (kernel signal times), per frame in `presentation.csv` | N/A |
| Flashes, suspected, HUD % | 96x54 copies of the pictures the game showed (`BB_FLASH=1`), races only | not shown |

## Flash detection

- **Confirmed:** at least 3 of the 4 steady parts of the race display (place, standings, fruit, lap) left and came back the same within 1 to 6 pictures.
- **Suspected:** only 2 did, or 3 or more blocks of the scene jumped away and back. Movement in the game can look like that.
- Frame times and waits for the GPU are written beside an event, never used to make one. The frame log's line is named only when it can be told for
  sure (`FrameMatch`), else N/A.
- `flashes.csv` holds the time, length and readings; `flashes/` holds the pictures before, during and after. They stay on the phone.

Tried on 60 earlier screen recordings of the game (80x36, one phone, 720p, 30 FPS):

| Recording | Confirmed | Before |
|---|---|---|
| two recording threads, 175 s (`sync1`) | 16 | the same 16 pictures found by the earlier analysis script |
| two recording threads, 175 s (`rb11`) | 13 | - |
| the 1.2.1 fix, 175 + 174 + 70 + 68 s (`v11`, `v21`, `vd11`, `vd21`) | 0 | 0 where compared |

The earlier script uses the same idea, so this shows agreement, not an independent truth. About one suspected scene event came every few minutes.
Looking at one picture took 30 to 100 microseconds on the computer.

## On the phone

Crash Cove, 1 minute each with the kart standing, one after the other (so each later run was warmer):

| | Panel off | Panel | Panel, flashes, GPU time |
|---|---|---|---|
| FPS (SurfaceFlinger) | 30.1 | 30.1 | 30.1 |
| Dropped by the screen | 2 of 1555 | 4 of 1541 | 2 of 1550 |
| CPU, all threads of the app (100 = one core) | 247 % | 251 % | 252 % |
| GPU MHz x load | not readable | 591 | 597 |
| GPU time per frame | - | N/A | 16.2 ms |
| Skin, end of the run | 45.4 °C | 46.6 °C | 47.5 °C |

One run each: differences this small are within what two equal runs can differ by.

- The detector looked at every picture of every race (1739, 9382 and 1689) and missed none; 1.1 to 1.6 ms per picture for the low-priority copy and 0.9 to
  1.5 ms to look at it, on a thread of its own.
- **No real flash happened**, not even with two recording threads, which gave 13 and 16 on earlier builds. A 170 s screen recording analysed apart from
  the app also found 0. So the phone shows no false alarm, but not yet that a real flash is caught there.
- One suspected event in about 7 minutes of racing: a dark round object (a bomb, by its look) passing close to the camera over the standings. Rightly not confirmed.
- Real drops stay visible: frame log 9 and 8 frames over 100 ms in two sessions (loading), all marked as spikes, not flashes. A 159 ms frame showed in both lines.
- Pause (home button, 7 s): readings N/A, the pause is not counted as a slow frame.
- The panel covered no control in any view, dragged onto ✕ it moved beside it, and taps on ✕ and ▼ reached the game. Arabic was looked at in the
  title screen only.

## Placement

`PanelLayoutTest` measures every place anew against each control's circle, the indicators and the race display: 8 screens (wide and upright), text scale
1.0 and 1.3, 13 languages on the usual phone and Arabic and English on the rest, three touch layouts, and 1500 made-up layouts. Nothing was covered.
With the default layout the usual phone (2480x1116) has no free place for the whole detailed view, so its times are shown alone (GPU, CPU, compile,
display); the rest comes back with smaller or hidden controls. A view too big for its place gives way to the next: detailed, times, compact, graphs, one line.

## Limits

- The places of the race display were read off USA pictures at 16:9 on one track; battle, time trial and split screen were not looked at.
- A flash that hits smoke or particles only is never more than suspected.
- The app is locked to landscape; upright was tested by calculation only.
- The copies use the GPU at low priority and a buffer is never held back for them; the cost was measured at 30 FPS only, on one track.
- The panel does not move the existing indicators' row, which covers part of the fruit counter.
