# GPU driver manager

**English** · [العربية](../ar/DRIVER_INSTALLATION.md)

Where: **Drivers**.

- The app carries **Turnip** (Mesa's open Vulkan driver for Adreno GPUs), version 26.3.2. It is the default, the only one tested in races,
  and needs nothing from you. Trying another driver is optional.
- The page shows your GPU, the driver in use, the one to start with, and the drivers on your phone.
- No root. Nothing in the system is replaced: the game loads the driver from the app's private folder. A driver never touches your game
  files, saves or mods.
- Tested on one phone only (Adreno 750). Of the downloaded drivers only Mr. Purple T30 was measured there: in one crowded place
  of the European game it held about 20 FPS and the bundled driver 30; in a light race both held about 30.

## What the labels mean

| Label | Meaning |
|---|---|
| Recommended | Tested here in races on your GPU model |
| Compatible, not tested | The driver itself lists your GPU and comes from a finished Mesa version. The game was not tried with it |
| Experimental | It lists your GPU but comes from an unfinished Mesa version, or it does not say which GPUs it supports |
| Slower | It runs, but was measured here slower than the bundled driver on your GPU model. The app asks before it is used |
| Not supported | It does not list your GPU, needs a newer Android, needs files of another phone, or failed in our tests |

Newer is not always better, so a newer version number never earns a better label. On Mali, Xclipse and PowerVR phones no Turnip driver is
offered: they work on Adreno only. There the app uses the phone's own driver, and the game has not been tried on such phones.

## Download a driver

1. Press **Download**. The app reads the release lists of six independent repositories on GitHub. Nothing else is contacted, and
   no driver is downloaded yet.
2. At the top stands one **suggested download** for your GPU. Under it each developer's releases, newest first; open a developer to see them.
   Press a file's name for its label and why, its SHA-256 and the developer's notes.
3. **Install** downloads the file and checks it; press **Cancel** to stop. The first time, the app reminds you that this is another party's
   program. Then it asks whether to use it; it is never switched on by itself.

**Where the suggestion comes from.** It is the choice the authors of the Eden emulator make for their players by Adreno model (read
2026-12-23), written in [recommended.txt](../../port/app/drivers/recommended.txt). It is not a test of this game. Where the bundled driver is
tested, as on the Adreno 750, that one stays "Recommended for the game". A driver measured slower there is not suggested: T30 on the Adreno 750.

**Preferred driver.** If another driver is in use on a GPU where the bundled one was tested in races, the main menu and the driver page say so,
with a button that goes back to it. On the main menu you can press **Keep the current one**; it is then not said again until you change the driver.

| Adreno | Suggested download |
|---|---|
| 600–639 | Mr. Purple EOL-24.3.4 |
| 640–699 | Mr. Purple T19 |
| 700–710 | Mr. Purple T29 |
| 711–899, not 750 | Mr. Purple T30 |

What is checked: that it comes from that repository over HTTPS; its size and SHA-256 against GitHub's; that the archive is whole, with safe
paths and sane sizes; that the library is a 64-bit ARM Vulkan driver which lists your GPU; and that it answers on your phone with Vulkan 1.3
and what the game needs. This last check runs in a separate small program, so a driver that crashes does not take the app with it. If
any check fails, nothing is installed.

**A driver is a program.** It runs inside the app and can read the app's files, saves included. These checks find damaged and unsuitable
files; they cannot prove that a developer is honest. Install only from people you trust.

## Add a driver from a file

**Add from a file** (.zip or .so), or copy files into `Android/data/dev.ctrnf.testapp/files/drivers/` and press **Advanced → Import
everything in the drivers folder**. The same checks apply, except those against GitHub.

## Choose and go back

- Pick a driver in the list. It is used from the next **PLAY**.
- **Go back to the bundled driver** appears while another one is chosen; **Restore System Driver** is under **Advanced**. On the Adreno 750 the game stopped with the phone's
  own driver in all our tests, so the app warns before using it there.
- **By itself:** if there is no picture within 60 seconds, the game ends before its first picture, the phone restarts during the
  first try, or the GPU stops twice in a row while playing, the app marks the driver *Failed* and goes back to the bundled one. Where the
  bundled one does not support the GPU, it goes back to the phone's own.
- Each driver has its own shader cache. The first races with a new driver may stutter; the cache of the earlier driver is kept for your return.
- ⓘ beside an added driver shows its details; 🗑 removes it after asking. The bundled driver and the phone's own cannot be deleted.
- Updating the app keeps the added drivers and your choice. One choice serves both editions of the game.

## Compare two drivers

Under **Compare two drivers**, switch on **Measure the next start**, press PLAY and drive. Do the same race 3 times with each driver: same edition,
resolution, frame limit and phone performance mode, not charging, starting from a similar temperature, two minutes or longer.
The app shows FPS, 1% low, frame time, GPU load, power (where the phone reports it), temperature, GPU stops and Vulkan errors. It leaves out
races under other conditions and says "not enough to judge" until each driver has 3. It cannot see which track you played.
