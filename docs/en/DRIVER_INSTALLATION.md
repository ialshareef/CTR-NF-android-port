# GPU driver manager

**English** · [العربية](../ar/DRIVER_INSTALLATION.md)

Where: **Graphics → GPU Driver Manager**.

- The app carries **Turnip** (Mesa's open Vulkan driver for Adreno GPUs), version 26.3.2. It is the default, the only one tested in races,
  and needs nothing from you. Trying another driver is optional.
- The page shows your GPU, the driver in use, the one to start with, and the drivers on your phone.
- No root. Nothing in the system is replaced: the game loads the driver from the app's private folder. A driver never touches your game
  files, saves or mods.
- Tested on one phone only (Adreno 750). No downloaded driver has been measured by this project.

## What the labels mean

| Label | Meaning |
|---|---|
| Recommended | Tested here in races on your GPU model |
| Compatible, not tested | The driver itself lists your GPU and comes from a finished Mesa version. The game was not tried with it |
| Experimental | It lists your GPU but comes from an unfinished Mesa version, or it does not say which GPUs it supports |
| Not supported | It does not list your GPU, needs a newer Android, needs files of another phone, or failed in our tests |

Newer is not always better, so a newer version number never earns a better label. On Mali, Xclipse and PowerVR phones no Turnip driver is
offered: they work on Adreno only. There the app uses the phone's own driver, and the game has not been tried on such phones.

## Download a driver

1. Press **Look for drivers**. The app reads the release lists of five independent repositories on GitHub. Nothing else is contacted, and
   nothing is downloaded yet.
2. Press a file: you see its label and why, version, date, size, SHA-256 and the developer's notes.
3. **Download and install** fetches it and checks it. Then the app asks whether to use it; it is never switched on by itself.

What is checked: that it comes from that repository over HTTPS; its size and SHA-256 against GitHub's; that the archive is whole, with safe
paths and sane sizes; that the library is a 64-bit ARM Vulkan driver which lists your GPU; and that it answers on your phone with Vulkan 1.3
and what the game needs. This last check runs in a separate small program, so a driver that crashes does not take the app with it. If
any check fails, nothing is installed.

**A driver is a program.** It runs inside the app and can read the app's files, saves included. These checks find damaged and unsuitable
files; they cannot prove that a developer is honest. Install only from people you trust.

## Add a driver from a file

**Add a driver from a file (.zip or .so)…**, or copy files into `Android/data/dev.ctrnf.testapp/files/drivers/` and press **Import everything
in the drivers folder**. The same checks apply, except those against GitHub.

## Choose and go back

- Pick a driver in the list. It is used from the next **PLAY**.
- **Go back to the bundled driver** and **Restore System Driver** are always one press away. On the Adreno 750 the game stopped with the phone's
  own driver in all our tests, so the app warns before using it there.
- **By itself:** if there is no picture within 60 seconds, the game ends before its first picture, the phone restarts during the
  first try, or the GPU stops twice in a row while playing, the app marks the driver *Failed* and goes back to the bundled one. Where the
  bundled one does not support the GPU, it goes back to the phone's own.
- Each driver has its own shader cache. The first races with a new driver may stutter; the cache of the earlier driver is kept for your return.
- **Information or delete: …** shows an added driver's details and removes it after asking. The bundled driver and the phone's own cannot be deleted.
- Updating the app keeps the added drivers and your choice. One choice serves both editions of the game.

## Compare two drivers

Under **Compare two drivers**, switch on **Measure the next start**, press PLAY and drive. Do the same race 3 times with each driver: same edition,
resolution, frame limit and phone performance mode, not charging, starting from a similar temperature, two minutes or longer.
The app shows FPS, 1% low, frame time, GPU load, power (where the phone reports it), temperature, GPU stops and Vulkan errors. It leaves out
races under other conditions and says "not enough to judge" until each driver has 3. It cannot see which track you played.
