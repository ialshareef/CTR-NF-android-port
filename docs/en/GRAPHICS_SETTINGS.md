# Graphics and display settings

**English** · [العربية](../ar/GRAPHICS_SETTINGS.md)

Two separate things, both on the **Graphics** page:
- **Rendering resolution** sets how many pixels the game renders. This affects heat, battery and FPS.
- **▸ Display** sets where that picture goes on your screen. It costs nothing.

## Graphics: render resolution

Five buttons, from 180p to 1080p; the others are under **More resolutions**. The chosen one is golden, and a line under the row says what it is for.
(Up to 1.4.1 these were presets named Performance, Saver, Native and so on; your choice is kept.)

| Button | Limits | Notes |
|---|---|---|
| 180p | 30, 45, 60 | the lightest, with a very blurred picture |
| 360p | 30, 45, 60 | a soft picture; the one we suggest for 60 FPS |
| 480p | 30, 45, 60 | clearer; at 60 FPS the GPU works near its limit in the heaviest scenes |
| 720p | 30 | cool, for long sessions or hot rooms |
| **1080p** (default) | 30 | the game's own resolution |
| *More:* 900p | 30 | upscaled to 1080p with FSR 1 |
| *More:* 1440p | 30 | sharper, but very slow: 19 FPS in a race on the test phone (European edition; not measured on the USA edition), and hot |
| *More:* 2160p | 30 | not available on the test phone: the game crashes at start |

- Only the 3D scene gets smaller. Menus, numbers and the map stay sharp.
- 180p and 360p need no new preparation: the app makes them from the 480p file.
- On an Adreno 7xx, before you choose anything here, the **Play** page suggests 720p with one tap (from 1.1.0). It was measured on an Adreno 750.
- **Motion blur** can be turned off.
- Lowering quality is never required. It is there for heat and battery.
- Resolutions other than 1080p need the resolution files that **Game setup → Prepare game files** makes from your own game (from 1.1.0; in 1.0.0,
  `tools/mods/make_packages.py` on a computer).
- The European edition uses its own files, `graphics-CUSA14876/`, made the same way from its own executable. Turning motion
  blur off works on it from 0.9.6-beta, and 60 FPS from 1.5.0.
- Not available in this version: texture quality, shadows, anti-aliasing, filtering, effects quality.
- The game runs at its own **30 FPS** cap. **Smoothness → Frame limit** has two experimental ones for both editions, **45 FPS** and **60 FPS**,
  at 180p, 360p or 480p without motion blur. Choosing a higher resolution goes back to 30.
- 45 FPS needs a screen running at 90 Hz for even motion. The game asks for it, but some phones stay at 60 Hz (the
  test phone does on *Auto*). Then choose 90 Hz in the phone's display settings, and set it back afterwards if you like.

## Display: placing the picture

| Mode | What you see | Distortion | Crop |
|---|---|---|---|
| **Fit / Maintain Aspect Ratio** (default) | the whole 16:9 picture, black bars at the sides on long phones | none | none |
| Stretch | fills the whole screen | yes: stretched sideways | none |
| Crop to Fill | fills the screen in the picture's own shape | none | the top and bottom are cut |
| Integer Scaling | a whole multiple of the picture's pixels (1× on most phones) | none | none; borders may be large |
| Custom Aspect Ratio | the whole picture in a shape you choose: 4:3, 16:10, 16:9, 18:9, 20:9, 21:9 or your own W:H | if the shape differs from 16:9 | none |

- **Picture size** (50–100 %) shrinks the picture inside the screen, for example to keep it clear of a camera cutout
  or rounded corners.
- A live preview on the page shows the result before you play.
- The choice is saved in `settings/display.properties`. It stays after closing the app, after restarting the phone and
  after updating the app.
- It applies the next time the game screen opens: no reinstall, no game restart.
- Display modes are done by the presenter with the screen layer's geometry: no copy and no shader, so no FPS cost.

## Reading the device indicators

While playing, a small card shows the **FPS** in large golden numbers and, under it, a line each for the **CPU** and **GPU**: usage,
clock and temperature, with a bar for the usage. CPU usage is what the game uses of all cores together, and its clock is the fastest core's. Usage
and clock have their own buttons (**Usage**, **MHz**). Under the other readings the bar is full at the red limit. You can add:
- the **battery** and **device** (surface) temperatures, and Android's own heat state (**Thermal**);
- **RAM** used of the phone's total, and the **game**'s own memory;
- in rooms: ping (on from the start), jitter, packet loss and the connection type.

**Drag the card** to any place; it stays there the next time.

The number's colour:
- **green**: below the target, comfortable;
- **white**: normal;
- **orange**: nearing a limit;
- **red**: at a limit.

N/A means that sensor cannot be read on your device: nothing is guessed. FPS also shows N/A while the game is paused; after you continue, the number
comes back once about a second of new frames has been counted. While the game starts it shows "…". Limits come from your own phone's thermal
trip points, so they differ between devices. Tap the card for the exact limits.

**Choose what you see** (from 1.4.0): **Graphics → Readings over the game (overlay)** has one switch for everything and one for each reading. While
playing: swipe from the right edge and touch a reading; golden is shown. That works at once. In an [internet room](INTERNET_ROOMS.md#the-ping) the ping and the state of the
connection are there too.

When orange or red stays on, choose a lower resolution, or 30 FPS.

## Measurement panel and frame-time graph

**Graphics → Measurements while playing → Detailed measurement panel** turns it on or off (off by default). It takes effect the next
time the game starts, and also writes a session file to `perf/`.

- Tap: one line, compact or detailed. Double-tap: shrink to a small tag. Hold: text size. Drag: another place.
- The panel looks for a place that covers no touch control, no device indicator and nothing of the race display, also with your own touch layout. Its
  text follows your phone's font size and gets smaller when there is little room. When a view has no free place, a smaller one is shown: on
  a phone the detailed view often shows only its times (GPU, CPU, shader compile, display). Hidden or smaller controls leave more room for all of it.
- The graph shows the last 8 seconds from the game's own frame log, updated about once a second, as two lines over the same time. **ms** (scale at the
  left): each frame's time, higher is slower; the bright line is the target (33 ms at 30 FPS, 22 ms at 45 FPS, 17 ms at 60 FPS). **FPS** (blue, scale
  at the right): worked out from each frame's own time, so a single long frame shows as a drop.
- **Orange bar**: a slow frame (1.4 times the target or more). **Red bar**: a severe drop (3 times or more). The line above
  counts them and gives the worst frame. **Grey line**: no new frames are arriving (loading or paused).
- *Resolution* is what you chose. *Measured* is the size the engine itself reported when it first drew the scene
  (N/A until then). Above 1080p or below it, the picture is then scaled for the screen.
- N/A means there is no reading. The time the game is paused is a gap in the graph and is not counted as a drop.
- Two experimental switches appear under the panel's own, both off: **Detect visual flashes** looks at small copies of the real pictures, only in races,
  and counts *Flashes* (the race display was gone or damaged for 1 to 6 pictures and came back) apart from *Suspected* (a smaller change, maybe just
  movement). A slow frame alone is never counted. **Measure real GPU time** uses the GPU's own timestamps. Both add work for the device.

## Quick settings while playing

Swipe inward from the **right edge**, away from the touch buttons. The game goes on, and a stick or button you hold
stays held. Close it with **Close** or Back. With gesture navigation, Android's Back swipe works from the left edge
only during the game.

Start the swipe above the very bottom of the screen. A swipe that starts there is Android's own Home gesture, and
the phone may show "Swipe up again". The game is not affected.

Every settings change is written to `settings-changes.log` in the app's folder on the phone, with the time and what
made it. Use it when a setting changed and you do not know why.

| Changes at once | Needs a game restart | Needs the app closed and opened |
|---|---|---|
| game volume (until the game is closed), touch controls, device indicators, view of the measurement panel | resolution, motion blur, frame limit, mods, display mode, GPU driver, measurement panel on/off | frame pacing |
