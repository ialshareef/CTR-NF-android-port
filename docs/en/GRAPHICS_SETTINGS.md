# Graphics and display settings

**English** · [العربية](../ar/GRAPHICS_SETTINGS.md)

Two separate things, both under **Settings**:
- **Graphics** sets how many pixels the game renders. This affects heat, battery and FPS.
- **Display** sets where that picture goes on your screen. It costs nothing.

## Graphics: render resolution

| Preset | 3D scene | Notes |
|---|---|---|
| Performance | 720p | coolest, for long sessions or hot rooms |
| Saver | 900p | upscaled to 1080p with FSR 1 |
| **Balanced** (default) | 1080p | the game's own resolution |
| Quality | 1440p | sharper, but very slow: 19 FPS in a race on the test phone (European edition; not measured on the USA edition), and hot |
| Ultra | 2160p | sharpest, warmest; check the indicators |
| Custom | your values | |

- **Motion blur** can be turned off.
- Lowering quality is never required. It is there for heat and battery.
- Resolutions other than 1080p need the `render-*.bin` files made by `tools/mods/make_packages.py` from your own game.
- The European edition uses its own files, `graphics-CUSA14876/`, made the same way from its own executable. Turning motion
  blur off works on it from 0.9.6-beta; 60 FPS is not available on it.
- Not available in this version: texture quality, shadows, anti-aliasing, filtering, effects quality.
- The game runs at its own **30 FPS** cap. 60 FPS needs the experimental 60 FPS mod.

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

While playing, small chips at the top show:
- **FPS**;
- the **device** (surface) temperature;
- **battery**, **CPU** and **GPU** temperatures;
- **RAM** used of the phone's total;
- the **game**'s own memory.

The number's colour:
- **green**: below the target, comfortable;
- **white**: normal;
- **orange**: nearing a limit;
- **red**: at a limit.

N/A means that sensor cannot be read on your device: nothing is guessed. Limits come from your own phone's thermal
trip points, so they differ between devices. Tap the chips for the exact limits.

Turn them off in **Settings → Performance**. When orange or red stays on, lower the preset (Saver or Performance).
