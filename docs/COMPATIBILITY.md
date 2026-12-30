# Device compatibility

**English** · [العربية](ar/COMPATIBILITY.md)

Phones on which CTR port has really been run. **Only one phone so far**, so every report helps, including "it doesn't work".

**[Report your device](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=device_compatibility.yml)**
(about two minutes, no game files)

## Tested devices

| Device | Chip / GPU | Android | App | Turnip driver | Edition | Recommended preset | Result | Notes |
|---|---|---|---|---|---|---|---|---|
| REDMAGIC 9 Pro (NX769J) | Snapdragon 8 Gen 3 / Adreno 750 | 16 | 1.0.0, and test builds of 1.1.0, 1.2.0, 1.2.1, 1.2.2, 1.3.0, 1.4.0 and 1.4.1 | Bundled, Mesa 26.3.2 | USA CUSA13795 | **Performance (720p)** | ✅ Playable | About 30 FPS in races. Checked by the developer |
| REDMAGIC 9 Pro (NX769J) | Snapdragon 8 Gen 3 / Adreno 750 | 16 | 0.9.5-beta, test builds after it, 1.4.0-beta.5 and test builds of 1.4.1 | Bundled, Mesa 26.3.2 | Europe CUSA14876 | **Performance (720p)** | ✅ Playable | 29.9 FPS in races |

**Result:** ✅ Playable: races can be finished · ⚠️ Problems: races start, but with faults · 🟡 Menus only · ❌ Does not
start. A row describes one person's phone, driver and settings; another phone of the same model may differ.

## Settings on the tested phone

| Setting | Measured in races | Advice |
|---|---|---|
| Performance, 720p | 30.0 FPS (USA), 29.9 (Europe) | Best choice for long sessions |
| Custom, 480p without motion blur, 30 FPS | 30.0 FPS (USA) | The coolest: in a heavy scene about 1.5 W less than 720p and about 1 °C cooler after four minutes. Softer picture |
| Saver, 900p upscaled to 1080p | 28.9 FPS (Europe) | Sharper; dips when the phone is warm |
| 1080p | Close to 30 FPS, but under 29 in about 15% of the seconds of a 20-minute run (USA) | Warms the phone by about 2 °C per minute |
| 45 FPS option, 480p, both editions | 44.5–44.9 FPS for up to 9 minutes | Experimental: about 50 °C at the surface after 9 minutes; set the screen to 90 Hz |
| 60 FPS option, 480p | 58.3–59.7 FPS for 3–4 minutes (USA); 59–60 while driving, 48–57 around the start (Europe) | Experimental: heats quickly, and a GPU error can stop the game |
| 60 FPS option, 360p, both editions (1.5.0) | 58–60 while driving, with a short fall to 53–57 around the start, in races of about a minute | Experimental, as above. The suggested one for 60 FPS |
| 60 FPS option, 180p (1.5.0) | 57–60 while driving, short falls around the start (Europe) | Experimental, as above. Very blurred picture |
| 1440p | 19 FPS (Europe) | Too slow |
| 2160p | Crashes at start | Not available |

The game's own limit is 30 FPS. Resolutions other than 1080p need files that **Game setup → Prepare game files** makes from your own game.

## Other devices

| GPU | What to expect |
|---|---|
| Other Adreno 7xx | The target, but **not tested**. Start with the bundled driver and Performance (720p) |
| Adreno 6xx, Adreno 8xx | **Not tested**; it may not start. Reports are welcome |
| Mali, PowerVR, Xclipse | Not expected to work: the bundled Turnip driver is for Adreno only |

You also need Android 11 or newer and a 64-bit ARM phone ([requirements](en/INSTALLATION.md)).

## How to report

1. Use the bundled GPU driver first and choose **Performance (720p)**, or 1080p if you have not made the resolution files.
2. Play one or two races. **Stop if the phone gets very hot.**
3. Fill in the [device form](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=device_compatibility.yml):
   phone, chip, Android and app versions, driver, edition, preset, and how far it got.
4. If it failed, attach the report from **Settings → Run log and diagnostics → Export diagnostics report**.

**Never attach game files or saves.** Reports with enough detail are added to the table above with a link to the report.
