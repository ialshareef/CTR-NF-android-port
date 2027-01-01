# Changelog

**English** · [العربية](../ar/CHANGELOG.md)

## 1.5.0-beta.5 (2027-01-02)

**This is a beta.** It installs over 1.5.0-beta.4, 1.4.1 and earlier versions; saves, settings and mods are kept. Going back to 1.4.1 means uninstalling, so export your saves first.
The part that runs the game is the same as in 1.4.1.

- **Extracted games are taken as they are.** The app finds the game in PS4 PKG Tool's `Image0` and `Sc0` folders, and reads the 1.21 update from a folder of its own beside the base game. Nothing has to be merged or copied. PKG files themselves are not opened, and the app now says so and what to do.
- Tried on the phone with the European edition: the base game as `Image0` and `Sc0` with the update in a folder beside it. Those folders were made by splitting a merged copy; a folder made by PS4 PKG Tool itself has not been tried yet.

## 1.5.0-beta.4 (2027-01-01)

**This is a beta.** It installs over 1.5.0-beta.3, 1.4.1 and earlier versions; saves, settings and mods are kept. Going back to 1.4.1 means uninstalling, so export your saves first.
The part that runs the game is the same as in 1.4.1.

- **The driving view is what a race starts with** when you have not chosen another. In it the app accelerates for you; auto-accelerate can be turned off in the quick settings.
- **The pause button (OPT) is in the driving view too**, between the fruit and the lap. It opens the game's own pause menu.
- **Change the view during a race:** swipe in from the right edge and choose driving view, all buttons or no buttons. The swipe now also works where a button lies on the edge; before, it opened nothing there.
- **The button editor keeps every change at once.** There is nothing to save, a change survives when the app is closed, and **Undo** takes back up to 50 steps.
- **The phone's status bar is hidden in every page of the app**, so the clock and other apps' notification icons are not over it. A swipe down from the top shows it for a moment.
- **The menu button ☰ no longer covers the race clock**; it is under it now. If you moved it yourself, it stays where you put it.
- **The Multiplayer page has a back arrow** like the other pages, and Settings no longer says that online play is not available.
- **In Arabic:** names such as "Bundled Turnip", backup dates, achievement names and the gamepad button list are shown in the right order. Backups show a date and a time in every language.
- **Upright, the whole main menu fits** on the test phone; before, its last row was cut off.

**Not tested:** a race to the finish with this version, the USA edition with this version, and other phones.

## 1.5.0-beta.3 (2026-12-31)

**This is a beta.** It installs over 1.5.0-beta.2, 1.4.1 and earlier versions; saves, settings and mods are kept. Going back to 1.4.1 means uninstalling, so export your saves first.
The part that runs the game is the same as in 1.4.1.

- **Fixed: a computer could not join a room while its host was playing.** The question "A computer asks to join" was only on the room's page, which the host cannot reach during the game, and the computer
  got "Connection timed out". It now shows as a small bar over the game with **Allow** and **Refuse**, and does not stop the race. With a controller, **Allow** is in the pause menu.

**Not tested:** Refuse, Allow pressed with a real controller, players on other networks, a race to the finish in a room with this version, and other phones.

## 1.5.0-beta.2 (2026-12-31)

**This is a beta.** It installs over 1.5.0-beta.1, 1.4.1 and earlier versions; saves, settings and mods are kept. Going back to 1.4.1 means uninstalling, so export your saves first.
The part that runs the game is the same as in 1.4.1.

- **A new card for the readings.** The FPS stands in large golden numbers, with usage, clock and temperature of the CPU and GPU under them. Drag it to any place on the screen.
- **Fewer readings from the start:** FPS, CPU and GPU, and the ping in rooms. The others are turned on when you want them. What you had chosen yourself is kept.
- **Quick settings with the app's own look:** its moving picture, letters and buttons. The readings are at the top, one touch each. The pause menu and the game screen's dialogs match.

**Not tested:** other phones. (The readings in a multiplayer room were tried with 1.5.0-beta.3.) Usage and clock of the GPU need a phone that lets apps
read them (seen on an Adreno 750); elsewhere they show N/A.

## 1.5.0-beta.1 (2026-12-31)

**This is a beta.** It installs over 1.4.1 and earlier versions; saves, settings and mods are kept. Going back to 1.4.1 means uninstalling, so export your saves first.
The part that runs the game is the same as in 1.4.1.

- **Resolution buttons.** The Graphics page has a row of buttons: 180p, 360p, 480p, 720p and 1080p. 900p, 1440p and 2160p are under **More resolutions**. Your present choice is kept, and no new preparation of the game files is needed.
- **60 and 45 FPS at 180p, 360p and 480p, on both editions.** 60 FPS was only at 480p and only on the USA edition. On the test phone 360p held 58–60 FPS while driving, with a short fall around the start; choosing 60 FPS from a higher resolution now takes 360p.
  It stays experimental: the phone heats quickly, and in earlier tests a GPU error stopped the game now and then.
- **The performance recorder no longer stops the game for a moment every 5 seconds.** It was visible only with the detailed panel on.

**Not tested:** a whole race to the finish at 60 FPS, long sessions, other tracks, 180p and 480p at 60 FPS on the USA edition with this version, and other phones.

## 1.4.1 (2026-12-30)

It installs over 1.4.0 and earlier versions; settings, saves, mods, touch layouts and game setup are kept. The part that runs the game is the same as in 1.4.0.

- **The preferred graphics driver is named.** When a driver that was measured slower on your GPU, or one we did not try on it, is in use, the main menu and the drivers page say which
  one we recommend, and one tap takes it. You can also keep yours. So far this is for the Adreno 750, the only GPU we tested. On the test phone Mr. Purple's Turnip T30 held about 20 FPS in a heavy scene of the European game and the bundled driver 30.
- **European edition:** the app and the guides now call it supported and tested, like the USA one. 60 FPS stays for the USA edition only.
- **Arabic main menu:** it stood at the wrong side for a moment when it opened. It is in its place from the first picture.

**Measured on the USA edition** ([details](../../analysis/USA_PACING_AND_HEAT_20261230.md)): **Frame pacing** on the Graphics page makes the picture more even and does not warm the phone more. 480p at
30 FPS (**Custom**) uses about 1.5 W less than 720p in a heavy scene, with a softer picture.

**Not tested:** a whole race to the finish, long sessions, rooms with this version or together with 1.4.0, and other phones.

## 1.4.0 (2026-12-30)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.3.0, the 1.4.0 betas and earlier versions; settings, saves, mods, touch layouts and game setup
are kept. Going back to an older version means uninstalling, so export your saves first. It holds everything from the five 1.4.0 betas. What is new since 1.3.0:

- **Multiplayer on the same Wi-Fi:** race friends, each on their own phone. One opens a room, the others scan its code. No internet, no account and no other app. Rooms
  have a save of their own. **Two phones with each other were not tried yet,** only one phone with a computer. [Guide](WIFI_MULTIPLAYER.md).
- **Internet rooms and a public server (experiment):** with a room code, or with whoever is online. **The players of a room can learn each other's IP address;** on the
  public server these are strangers. Tried in one home only. [Guide](INTERNET_ROOMS.md).
- **Steer by tilting the phone,** in races, with three sensitivities and an **Auto-drive** button. Off until you turn it on under **Controls → Touch controls**.
- **Driving view and a clean screen:** few buttons in a race, only the useful ones in menus and scenes, none while the game loads. Touch the screen to see the buttons for
  four seconds. Racing icons on the buttons; the plain look can be chosen instead. The left stick's first place moved to the right, off the racers' pictures.
- **Game language:** the game's texts and voices can have another language than the app (**Settings → Game language**), among those your edition has.
- **Added tracks on the European game** find the files they expect from the USA game in your own copy. A load that will not finish says so and names the mod.
- **Choose each reading over the game:** FPS, ping and the state of the connection, temperatures, memory. Swipe in from the right edge for each player's ping.
- **The part that runs the game now stands on OCTR 0.9.14.** In short races the speed was the same as before (30 FPS).
- **New permissions,** used only for rooms: the camera (to read the code), notifications, Wi-Fi state, and a background service that keeps a room open.

**Corrected since 1.4.0-beta.5:** after leaving a battle, the menus showed the driving buttons, without the arrows, until the next choice.

**Not tested:** two phones in one room, rooms between two homes, a whole race to the finish with this version, the results screen with the new buttons, the Calm and Fast tilt
sensitivities, the USA edition's races with this version, long sessions, and other phones.

**Known:** if two separate lobbies open in one room, they do not merge. One of the players leaves and searches again. In a room everybody needs the same version.

## 1.4.0-beta.5 (2026-12-30)

**This is a beta.** It installs over 1.4.0-beta.4 and earlier versions; saves, settings and mods are kept. Going back to 1.3.0 means uninstalling, so export
your saves first. In a room everybody needs the same version.

- **Steer by tilting the phone,** in races. Off until you turn it on under **Controls → Touch controls**, or in a race from the right edge. Three sensitivities. While it is on,
  an **Auto-drive** button keeps the gas pressed after one touch.
- **Driving view:** few buttons during a race: a jump and drift to each side, the weapon, the brake and the camera, with auto-accelerate. The small button at the top goes round
  all the buttons, the driving view and no buttons.
- **A clean screen:** in menus only the arrows, ✕ ○ □ △ and L1/L2/R1/R2; in the opening and in scenes only △; nothing while the game loads. Touch the screen to see the
  buttons for four seconds. In a race the arrows are gone while the left stick is shown. It can be turned off.
- **Racing icons on the buttons,** and L1 and R1 now show a drift to their own side. The plain look can be chosen instead.
- **The left stick's first place moved to the right,** so that it leaves the racers' pictures free. A place you chose yourself stays as it is.
- **Hiding the buttons** no longer lets go of a button that Sticky Hold keeps pressed.
- **Rooms:** the game's clock no longer goes back when the phone corrects its time, which could throw the other players out of a room. An invitation that the game gave up
  can be asked for again.

**Not tested:** battles and the results screen with the new buttons, the Calm and Fast sensitivities, rooms with this version, long sessions, and other phones.

## 1.4.0-beta.4 (2026-12-29)

**This is a beta.** It installs over 1.4.0-beta.3 and earlier versions; saves, settings and mods are kept. Going back to 1.3.0 means uninstalling, so export
your saves first. In a room everybody needs the same version.

- **The part that runs the game now stands on OCTR 0.9.14,** the newest version of the PC project this port is based on. It brings OCTR's own corrections since the version used
  until now. In short races on the test phone the speed was the same as before (30 FPS). OCTR's online service is not part of this app.
- **A room with a computer no longer crashes the phone's game** when the vote falls on a track that only the PC version has. The phone goes back to its lobby instead, without a
  message that says why. Phones cannot play those tracks.
- **Matchmaking with a computer:** the computer waits up to two and a half minutes for a phone to open the lobby, so that the vote shows tracks everybody has.
- **Pictures that stay half loaded:** the app now looks at freshly loaded pictures a second time and loads them again if they changed. This is meant for a red square seen once in a
  track's preview online. It has not been seen since, but it was rare, so we cannot say that it is gone.

**Not tested:** a whole race to the finish with this version, long sessions, and the USA edition on the phone.

**Known:** if two separate lobbies open in one room, they do not merge. One of the players leaves and searches again.

## 1.4.0-beta.3 (2026-12-28)

**This is a beta.** It installs over 1.4.0-beta.2 and earlier versions; saves, settings and mods are kept. Going back to 1.3.0 means uninstalling, so export
your saves first.

- **"Wi-Fi race" is now called "Multiplayer",** because it holds the same Wi-Fi, internet rooms and the public server.
- **Internet rooms (experiment):** race friends who are somewhere else, with a room code. No account and no other app. The phones connect directly where
  their routers allow it, otherwise through a relay that cannot read what it passes on. **The players of a room can learn each other's IP address.** It was
  tried with one phone and one computer in the same home only. How it works and its limits: [Race over the internet](INTERNET_ROOMS.md).
- **Public server (trial):** play with whoever is online, without a code. The page shows who is there, the app puts you in a room with them, and the game's own
  Matchmaking brings you together. **Strangers in your room can learn your IP address.** Tried with one phone and one computer in the same home, not yet with strangers.
- **Matchmaking works in every room,** also on the same Wi-Fi. Tried with a phone and two computers in one race.
- **The app's service or your own:** internet rooms work without any setup. Whoever does not want to share the free daily limit can enter the address of a relay they
  run themselves; it travels in the room's code, so friends set nothing.
- **Computers in your rooms:** when you host, choose Ask me first, Always allowed or Not allowed. The app remembers it. (There is no ready-made program for the PC yet.)
- **A ping for each player:** swipe in from the right edge while playing to see everyone by name, best connection first. The list also appears for some seconds when
  somebody joins. In Wi-Fi rooms too.
- **The connection at a glance:** in internet rooms the ping stands next to the FPS with signal bars, and under it jitter, loss, direct or relay, and a
  warning when something is wrong.
- **Choose each reading:** Graphics → Readings over the game (overlay) has a switch for FPS, each connection reading, each temperature and the memory. The same
  list is in the quick settings while playing.

The game's own part (loader, graphics, Turnip) is the same as in 1.3.0.

## 1.4.0-beta.2 (2026-12-27)

**This is a beta.** It installs over 1.4.0-beta.1, 1.3.0 and earlier versions; saves, settings and mods are kept. Going back to 1.3.0 means uninstalling, so
export your saves first.

- **Wi-Fi race (beta):** race friends on the same Wi-Fi, each on their own phone. One opens a room, the others scan its code. No internet, no account and no
  public server. Rooms have a save of their own, so your main save is not touched. **Two phones with each other were not tried yet:** it was tried with one
  phone and one computer. How it works, its limits and what comes next: [Wi-Fi race](WIFI_MULTIPLAYER.md).
- New permissions, used only for rooms: the camera (to read the code), notifications (while a room is open), Wi-Fi state, and a background service that keeps a room open.

There is no internet play. The game's own part (loader, graphics, Turnip) is the same as in 1.3.0.

## 1.4.0-beta.1 (2026-12-27)

**This is a beta, tested on one phone model only (REDMAGIC 9 Pro).** It has the same package name as 1.3.0, so it **replaces** 1.3.0 and earlier versions
and cannot be installed beside them; settings, saves, mods, touch layouts and game setup are kept. **Going back** to 1.3.0 means uninstalling, which can erase
the app's data, saves included: export your saves first. What is new since 1.3.0:

- **Game language:** the texts and voices inside the game can have another language than the app. **Settings → Game language** offers those your
  edition has: English, French, German, Spanish, Italian and Arabic in the European one; English, French, Spanish and Portuguese in the USA one. It stays
  English until you choose, and saves are not touched.
- **Added tracks on the European game:** a track made on the USA game can count on files the European one keeps elsewhere, and then never finishes loading.
  The app now takes those files from your own game (about 210 MB of storage while such a mod is on). This was seen with two tracks only: Neo Bowser City,
  which now loads on the test phone, and Baku Christmas, tried on OCTR's PC version only; its files are locked, so this app refuses it.
- **Neo Bowser City** (version 1.3.1 of the track only) can be left without the game stopping. On the test phone it was loaded and left twice in one session,
  on the European game. **Not tested:** driving it to the finish, repeated races or a long session, and the USA game on a phone.
- **A load that will not finish says so:** it names the mod and the missing file and offers Exit Game or Wait. A load that is only slow is not affected.
- **Clearer about mods:** a mod with missing files is marked. Tracks locked for OCTR's PC version are refused with that reason; they cannot be opened on
  Android.
- **Another edition in the same folder** is noticed by itself: the app says so and shows that edition's saves and mods. Nothing is moved.

Online play is not part of this version. The game's own part (loader, graphics, Turnip) is the same as in 1.3.0.

## 1.3.0 (2026-12-25)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.2.2, the 1.3.0 betas and earlier versions; settings, saves, mods, touch
layouts and game setup are kept. What is new since 1.2.2:

- **A main menu like a racing game's:** a large PLAY and a leaning button for each page. The GPU drivers have a page of their own. It works by touch
  and by controller, fits low screens too, and has short sounds that can be turned off in Settings.
- **New backgrounds:** a jungle track on the main menu and a race circuit behind the other pages. Both were made with an AI image tool; they are not
  official art of the game. **Settings → Menu picture** puts a picture of your own on the main menu; it stays on your phone.
- **Mods from files:** characters, tracks, sounds and other mods made for OCTR's PC port, from a ZIP or RAR file or from a list of GameBanana's mods
  inside the app. Every file is checked, a mod is off until you turn it on, and it plays on a save of its own. Not every mod works. See the
  [mods guide](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.3.0/docs/en/MODS_GUIDE.md).
- **Pages open sooner:** compared with 1.3.0-beta.2 on the test phone, the way back to the main menu went from about 0.28 to 0.13 seconds and Graphics from about 0.27 to 0.10.
- No button of a controller closes the app, and the phone's own Back asks for a second press before it leaves the main menu.
- A long reason on the PLAY button (for example a lost folder permission) is no longer cut off.

**Corrected since 1.3.0-beta.3:** moving with a controller onto a choice or a switch, for example on the Graphics page, stopped the app. All three 1.3.0
betas had this. Tried with a simulated controller on every page, not yet with a real one.

The game's own part (loader, graphics, Turnip) is the same as in 1.2.2.

## 1.3.0-beta.3 (2026-12-25)

- **Pages open sooner.** The main menu, Graphics and Saves & Mods asked the phone's storage for the game's file, some of them several times, and waited for the answer each time. The app now remembers the answer and checks it in the background; PLAY still checks it before the game starts. On the test phone the way back to the main menu went from about 0.28 to 0.13 seconds and the Graphics page from about 0.27 to 0.10.
- A page is visible at once instead of fading in from nothing, and a tap right after a page change is accepted sooner.

## 1.3.0-beta.2 (2026-12-25)

- **By controller, going back no longer closes the app.** A controller's View button (and Xbox / PS) closed it at once from the main menu, so
  a second press after leaving a page ended the app. Now no button of a controller closes it.
- The phone's own Back asks for a second press before it leaves the main menu.

## 1.3.0-beta.1 (2026-12-25)

**This is a beta, tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.2.2 and earlier versions; settings, saves, mods, touch
layouts and game setup are kept. What is new since 1.2.2:

- **A main menu like a racing game's:** a large PLAY and a leaning button for each page. The GPU drivers have a page of their own. It fits low screens
  too, works by touch and by controller, and has short sounds that can be turned off in Settings.
- **New backgrounds:** a jungle track on the main menu and a race circuit behind the other pages. Both were made with an AI image tool; they are not
  official art of the game. **Settings → Menu picture** puts a picture of your own on the main menu; it stays on your phone.
- **Mods from files:** characters, tracks, sounds and other mods made for OCTR's PC port, from a ZIP or RAR file or from a list of GameBanana's mods
  inside the app. Every file is checked, a mod is off until you turn it on, and it plays on a save of its own. See the
  [mods guide](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.3.0-beta.1/docs/en/MODS_GUIDE.md).
- A long reason on the PLAY button (for example a lost folder permission) is no longer cut off.

The game's own part (loader, graphics, Turnip) is the same as in 1.2.2.

## 1.2.2 (2026-12-25)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.2.1 and earlier versions; settings, saves, mods, touch layouts and game
setup are kept. No new game features. What is new since 1.2.1:

- **European edition (CUSA14876):** no longer called experimental. Its executable was compared with the USA one: the same game code, built less than a
  minute earlier, with one function compiled differently. The app says instead that it was tested less and has no 60 FPS.
- 60 FPS stays unavailable on it: the game still stopped with a GPU error in 1 of 9 new test sessions (3 of 17 in all). The picture fix of 1.2.1 does
  not prevent that. The USA edition runs the same code, so its 60 FPS option may stop the same way.
- **Measurement panel:** a second line, in blue, shows FPS beside the frame time over the same 8 seconds, each with its own scale. FPS is each frame's
  own time, so a drop is not averaged away. The panel looks for a place that covers no touch control, no indicator and nothing of the race display,
  gets smaller when there is little room, and can be dragged to any place that is free of controls. The detailed view adds waits for the GPU, CPU time, shader compile time and
  the time between pictures on the screen; where the whole of it has no place, these times are shown alone. In some languages with enlarged
  letters the compact view is shown instead.
- **Two experimental measurements**, off by default, under the panel's switch: visual flash detection (looks at small copies of the real pictures, only
  in races) and real GPU time. Tried on one phone (REDMAGIC 9 Pro) in short races at 720p and 30 FPS; no real flash
  happened there, so finding one was only checked on earlier recordings.

## 1.2.1 (2026-12-24)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.2.0 and earlier versions; settings, saves, mods, touch layouts and game
setup are kept. Fixes only, no new game features. What is new since 1.2.0:

- **Picture:** the HUD, smoke and particles no longer vanish or scramble for one picture now and then. In recordings at 720p and 30 FPS: none in
  25 minutes with the fix, 31 in 21 minutes without it. The cause is narrowed down, not found to the line: the renderer now records its work
  on one thread instead of two. Not measured at 45 or 60 FPS or above 720p, where it may cost some speed.
- **Saves:** a restore cut short (the phone turned off) is put right when the app opens and before the game starts, not only on the Saves page;
  before, the game could have begun a new save. Restoring a backup changes the save and its details together or not at all, and a backup is
  compared with the save before it counts. Tried on the phone with a made-up save only.
- **Updates:** a stable version is offered only stable updates unless you turn on **Offer beta versions too**; beta.10 counts as newer than beta.9;
  a file already downloaded is found again. Installing an update from inside the app would have closed it on Android 11 and 12: corrected,
  not tried on such a phone.
- Turning the phone no longer loses a download, a check or the message of a finished backup.
- The start screen no longer waits for the storage that holds the game folder.
- Diagnostics to copy leave out where your game folders are.

## 1.2.0 (2026-12-24)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.1.0 and the 1.2.0 betas; settings, saves, mods, touch layouts and game
setup are kept. The app's code is that of 1.2.0-beta.5. What is new since 1.1.0:

- **Sticky Hold for touch buttons:** a button you choose stays pressed after a tap until you tap it again, for example ✕ to keep
  accelerating. One ON/OFF switch, there only during a race; every other button stays ordinary. Tried in one race, with touches sent from a
  computer; not with real fingers, nor to the finish line. Not available in battles and the adventure hub. It replaces **Button Toggle**.
- **GPU Driver Manager:** see your GPU and driver, download Turnip drivers of six independent developers from GitHub, go back to a safe driver by
  itself when one fails. The bundled Turnip 26.3.2 stays the default and the only one tested in races. **No downloaded driver was tried with the
  game.**
- **Player name:** the name the game shows for you, chosen on the Play page. Saves are not changed.
- **App updates:** the app tries again when GitHub is not reached, says why, and offers the download page in the browser.

The betas below have the details.

## 1.2.0-beta.5 (pre-release): choose the Sticky Hold buttons

**Beta for testing. Back up your saves first.** Checked by automated tests and in one race on a REDMAGIC 9 Pro, with touches sent from a computer.

- **Sticky Hold works only on the buttons you choose**; all others, such as R1, L1 and ○, stay ordinary while it is ON. Choose them in the new
  **Sticky Hold** tab of the touch controls editor, with **Select All** and **Clear All**. At first only ✕ is chosen.

## 1.2.0-beta.4 (pre-release): drivers to download on a page of their own

**Beta for testing: not tried on a phone yet. Back up your saves first.** Checked by automated tests on a computer and real downloads from GitHub.

- **Graphics → GPU Driver Manager → Download**: each developer's releases with an **Install** button beside every file, progress and Cancel.
- **Suggested download** for your Adreno model, as the Eden emulator suggests it to its players. Not tried with this game; the bundled driver stays the
  recommended one where it is tested.
- Weab-chan is a new source and Mr. Purple comes first; 30 releases of each instead of 15.
- Drivers on the phone are cards; an added one has ⓘ and 🗑.
- App updates: if GitHub is not reached the app tries again by itself, says so in your language, and offers the download page in the browser.

## 1.2.0-beta.3 (pre-release): Sticky Hold in races, player name

**Beta for testing: not tried on a phone or with the real game yet. Back up your saves first.** Checked by automated tests on a computer.

- **Sticky Hold** is now one ON/OFF switch, and it exists only during a race. On, every button you tap stays pressed until the next
  tap; off, all are released. In menus, selection, loading, the countdown, the pause menu and the results every button is ordinary.
  It replaces the choice for each button of 1.2.0-beta.2.
- The loader reads from the game's own data whether you are racing, and drops held buttons itself the moment you are not
  (patch 0021). Not available in battles and the adventure hub.
- **Player name:** choose the name the game shows for you on the Play page, instead of "Player". Saves are not changed.

## 1.2.0-beta.2 (pre-release): Toggle Hold for touch buttons

**Not tried on a phone yet.** Checked by automated tests on a computer that send touches through the app's own input code.

- **Toggle Hold:** a touch button can stay pressed after one tap and be released by the next, for example ✕ to keep
  accelerating while the thumb does D-pad ▼ and jump. Chosen for each button in the editor; its function never changes.
- Held buttons are amber with a closed lock. **OFF** releases them all. Menus, leaving the app, hiding or changing the
  controls, a gamepad and exiting release them too. **The end of a race does not:** tap the button or **OFF** at the results.
- **It replaces Button Toggle**, which switched a button between two functions. Layouts keep every place, size and opacity; a button
  that had two functions keeps its primary one.

See [Touch controls](TOUCH_CONTROLS.md).

## 1.2.0-beta.1 (pre-release): GPU driver manager

**Not tried on a phone yet.** Checked by automated tests on a computer and against the real packages on GitHub.

**Graphics → GPU Driver Manager** replaces the GPU driver page. It shows your GPU, the driver in use and the one to start with; finds Turnip drivers in five
independent GitHub repositories; says for each whether it is recommended, compatible but not tested, experimental or not supported, and why;
and downloads, checks and installs one only after you ask. The bundled Turnip 26.3.2 stays the default, and nothing is switched on by itself.

- The phone's own driver can now be chosen, with a warning where the game is known to stop with it.
- A driver that shows no picture, or with which the GPU stops twice in a row, is left by itself for the bundled one (or the phone's own where
  the bundled one does not support the GPU).
- Each driver keeps its own shader cache, so trying one no longer costs the cache built with another.
- Two drivers can be compared from measured races. The app gives no verdict from too few races or races under different conditions.

See [GPU driver manager](DRIVER_INSTALLATION.md).

## 1.1.0 (2026-12-23)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.0.0; settings, saves, mods, touch layouts and game setup are
kept. The game's native libraries are the same as in 1.0.0.

**No computer needed:** **Game setup → Prepare game files** makes the boot files, the resolution files and the *Unlock Everything*
mod on the phone, from your own copy, for both editions. Your game folder is only read, files already right are left alone, and
replaced ones are kept. Compared on a computer: byte for byte the same as the computer tools' files. Importing boot files still
works.

**Suggested resolution:** on a phone with an Adreno 7xx where no graphics settings were ever chosen, the Play page suggests 720p with
one tap. Nothing changes by itself.

**Measurement panel:** a one-line view (FPS and surface temperature), drag it to any corner, and both choices are remembered. Tap changes
the view; the quick settings have the same choices.

**The app by controller:** move, select, go back and turn the pages with a gamepad, in the pages, the dialogs, the pause menu and the
screen after the game ends. What is chosen has a white frame.

**45 FPS (experimental):** **Graphics → Smoothness** now has one *Frame limit* choice: 30 (the default), 45 or 60 FPS. 45 renders at 480p,
works on both editions and heats the phone less than 60. Motion is even only on a 90 Hz screen: the game asks for it, and where the phone
stays at 60, choose 90 Hz in its display settings.
Measured with the kart standing still on one track: no GPU error in 10 races of up to 9 minutes on the two editions together. Long play
still gets hot (about 50 °C at the surface after 9 minutes), and above 30 FPS the kart may not drive exactly the same after touching a wall.

**GPU driver page:** the phone's own driver is shown with the reason it cannot be used, drivers older than the bundled one are
marked, and deleting one asks first.

**Shader cache as a file:** **Graphics → Advanced: GPU driver** exports this edition's shader cache to one `.zip` and imports it again,
for example after reinstalling the app. Every file in it is checked before the present cache is replaced; a damaged, cut-short or
foreign file changes nothing. Tried on the test phone (USA edition): 1,644 files,
17 MB in a 4.8 MB file, the same again after importing it, and the game loaded all 561 pipelines from it.

## 1.0.0 (2026-12-23), community release

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 0.9.6-beta; settings, saves, mods, touch layouts and
game setup are kept. The game's native libraries are the same as in 0.9.6-beta; only the launcher and the touch controls
changed.

**The app has five pages instead of ten:** Play, Graphics, Controls, Saves & Mods, Settings. Every setting is still there;
rarely needed ones are folded. [Where each one went](USER_GUIDE.md).

**New touch controls editor**
- A live preview beside the settings, or on the full screen.
- Changes are not stored until you touch **Save**. Leaving asks whether to save, discard or continue, and unsaved changes come
  back if the app was closed.
- Overlapping buttons turn red and must be moved apart before saving.

**Button Toggle (one button, two functions)**
- Set up in its own tab, in plain words, with a place to try it before saving.
- In the game, the new function appears above the button for a moment when you switch.
- Tested in a race with both ways of switching, by simulated touches; five buttons held at once also work.

**Languages**
- In Arabic, the app's dialogs run from the right, titles and buttons included.
- The new texts in the eleven languages beyond Arabic and English are AI-drafted and not reviewed by native speakers yet.

## 0.9.6-beta (2026-12-23), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.5-beta; settings, saves, mods and
game setup are kept. The game's native libraries are the same as in 0.9.5-beta; only the launcher changed.

**European edition (CUSA14876), still experimental**
- **Mods:** the *Unlock Everything* mod now works, made from **your own** European executable with
  `tools/mods/make_packages.py` (folder `mods-CUSA14876`). Each edition has its own mods and its own on/off choices, and a
  mod made for the other edition is refused with the reason.
- **Motion blur** can be turned off (before, the setting had no effect on this edition).
- **60 FPS is not available:** in our tests the game stopped with a GPU error in 2 of 8 sessions, and the kart did not
  drive quite the same as at 30 FPS. The app says so instead of offering it.

**Both editions**
- The 1440p choice now says how slow it is: 19 FPS in a race on the test phone (measured on the European edition).

**Languages**
- Long words and page titles are no longer cut in the middle, and the second line of an achievement or a status name
  starts under the first. In Arabic, folder names and file types inside brackets are in the right order.
- With a large font size or on a narrow screen: the message shown when the game stops has a line of its own above its
  buttons, page names in the menu stay on one line, and the Play page's columns go one under the other when there is
  little room.
- **Every text of the app is now in the language you choose**, in all 13 languages: instructions, explanations, error
  messages, trophy descriptions, and the names and descriptions of the project's own mods. Before, eleven languages
  showed these in English. AI-drafted, not yet reviewed by native speakers: corrections are welcome.
- Still as written: licences, the run log, Android's own messages, the trophies' official names, and other people's mods.

**While playing**
- **Quick settings:** swipe inward from the right edge for touch controls, device indicators, the measurement panel and the
  volume, without stopping the game.
- **Measurement panel** (Settings → Performance, off by default): small and fixed at the top left, with a live graph of the
  real frame times. Touch controls under it still work.
- **FPS indicator:** N/A while the game is paused, then the speed counted from the first frames after you continue.
- Two parts of the app can no longer overwrite each other's settings, and each settings change is written to
  `settings-changes.log` with its time and source.

**Know this about the 60 FPS option on the USA edition**
- It is unchanged and still opt-in, but the European tests used the same settings, so the GPU error may happen there too.
  The kart may also behave slightly differently than at 30 FPS. The recommended setting stays Performance (720p, 30 FPS).

**Tested**
- The quick settings, the panel (English and Arabic) and the N/A while paused: on the REDMAGIC 9 Pro, on earlier test builds.
- FPS after a pause, on the same phone (USA edition, 720p, test save): N/A for the whole of all six pauses. In the five
  where the game was then left running, the number was back in a picture taken 1.2 to 2 seconds after continuing (about
  10 seconds before): three times on the title screen (30 or 31), twice in a race (29 and 30). The graph went on without
  counting the pause as a drop, and started empty after a game restart.
- That test build showed 58 FPS for a moment while the game was starting. Those were black frames from before the game's
  first picture, not its speed; this release does not count them. Checked with an earlier build of this release, before the translations, on the same phone: "…"
  while starting, then 30, with no false number in 64 pictures.
- The same APK in two short races (USA edition, 720p, test save): N/A in three pauses, 30 again in pictures taken 1.5 to
  2.1 seconds after continuing; 30.0 FPS on average in the race without a pause; accelerating and steering by touch, and
  the ☰ button under the panel, work. Not confirmed inside a race: L1, L2 and L3 under the panel (they passed a separate
  check of the game screen on the phone). The panel covers the race timer and some of the racers' pictures.
- The settings fix: automated tests only.
- Languages: seen on the phone in Traditional Chinese (all pages) and in part in Arabic, German, French, Portuguese,
  Russian and Japanese, on earlier builds of this release. Italian, Korean, Polish, Spanish and Simplified Chinese: the
  main pages seen with this APK, upright and sideways. The messages over the game and the change for narrow screens:
  only measured on a computer, with the phone's own fonts, not seen on a phone.
- On the REDMAGIC 9 Pro, with test saves, on an earlier test build without the "While playing" changes: switching
  editions, the mod and motion-blur switches, and PLAY. European races: 720p 29.9 FPS, 900p 28.9 FPS. USA 720p race (on
  0.9.5 code): 30.0 FPS. Not tested: long European sessions, other phones.

## 0.9.5-beta (2026-12-22), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.4-beta; settings, saves, mods and
game setup are kept. Your graphics setting is not changed.

**New: an experimental 60 FPS option** (Settings → Graphics → **60 FPS**, opt-in)
- 480p rendering, no motion blur, and the game's 30 FPS limit lifted. USA edition only; greyed out on the European
  edition.
- Measured on the REDMAGIC 9 Pro (3–4 minute races): **58.3–59.7 FPS on average**, about 99% of seconds at 55 FPS or
  more in most races. 720p could only reach about 45 FPS, which is why the option uses 480p (softer image).
- **Not proven stable.** An earlier version of this option (vblank at 480 Hz, as the 60 FPS mod uses) stopped with a
  GPU error ("device lost") in 3 of 9 races. The option now keeps vblank at 60 Hz: 10 races without that error since.
  That is good evidence, not proof; no session longer than 4 minutes was tested.
- **Heat:** the phone warms about 3.5 times faster than at 30 FPS (about +7 °C in a 3-minute race) and reaches 52 °C
  skin temperature after roughly 4–5 minutes. It also drains the battery faster than a USB charger refills it. Use it
  for short sessions; the default (Performance, 720p, 30 FPS) stays the recommended setting.
- The 60 FPS mod still works as before (it keeps vblank at 480 Hz and wins if both are on).

**Tested**
- On the REDMAGIC 9 Pro, installed over 0.9.4-beta: saves, mods and settings unchanged. The figures above, on a test
  save; real driving and the race clock at 60 FPS are not tested yet. Automated: 25 mod and graphics checks, 2,459
  translation checks.

## 0.9.4-beta (2026-12-21), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.3-beta; settings, saves, mods and
game setup are kept. Only the launcher's translations changed.

**Translations**
- The Mods page's **Author:** and **Status:** labels are translated in the eleven partial languages (Chinese Simplified and Traditional,
  French, German, Italian, Japanese, Korean, Polish, Portuguese, Russian, Spanish). Before, a Japanese interface
  showed "Status: オフ". Like the rest of these languages, AI-drafted and not yet reviewed by native speakers.

**Tested**
- On the REDMAGIC 9 Pro, installed over 0.9.3-beta: the Mods page in Japanese shows 作者: and 状態:; back in English
  it shows Author: and Status:. Saves, mods and game setup unchanged. Automated: 2,459 translation checks.

## 0.9.3-beta (2026-12-21), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.2-beta; settings, saves, mods and
game setup are kept. Only the launcher's Mods page changed.

**Fix**
- The **60 FPS** and **Unlock Everything** packages you already have (made before 0.9.2, Arabic description only) now
  show their description in English in an English interface (and in Arabic in an Arabic one). 0.9.2-beta still
  showed Arabic for them. You don't need to make the packages again.

**Tested**
- On the REDMAGIC 9 Pro, installed over 0.9.2-beta: the Mods page in English shows both descriptions in English,
  with the new spacing; settings, saves and mods unchanged (110 files identical). Automated: 18 mod-text checks.

## 0.9.2-beta (2026-12-21), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.1-beta; settings, saves, mods and
game setup are kept. Only the launcher's Mods page changed; the game, its native libraries and the icon are as in 0.9.1-beta.

**Mods page**
- Mod descriptions follow the interface language: English for every language but Arabic, Arabic for Arabic. Packages
  made with the new `tools/mods/make_packages.py` carry both (`description` and `description_ar`); older packages keep
  showing their one description.
- An Arabic description stays right to left even when the interface is English, so punctuation and Latin words such as
  `_unlockAll` no longer jump around.
- More space between mods, so a mod's status line ("Invalid — …") no longer looks like part of the next mod.
- The 60 FPS description no longer names an internal report file.

**Tested**
- Offline (automated tests): the description choice and text direction (10 new checks; 2,623 launcher checks in all).
  Not yet tried on a phone in this build. Existing mod packages keep their one (Arabic) description until they are made
  again with the new `tools/mods/make_packages.py`.

## 0.9.1-beta (2026-12-21), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.0-beta; settings, saves, mods and
game setup are kept.

**New icon**
- A new launcher icon for **CTR port** (adaptive, monochrome and round, in every screen density).

**European edition: 720p**
- The European edition (CUSA14876) can now use the **720p resolution** (the Performance preset), like the USA edition.
  The patch places are found in your own European executable by code signatures (each must match exactly once), never
  by copying USA addresses, and the app uses the files only for the exact executable they were made from (SHA-256).
- Make the European files once on a computer with `tools/mods/make_packages.py` from your European `eboot.bin`, and put
  the new folder `graphics-CUSA14876/` into the app's files folder ([how](../../tools/mods/README.md)). Without them,
  Europe runs at 1080p as before. The motion-blur patch and the mods stay USA-only.
- On the test phone, a European race at 720p ran at 30 FPS with about 22 % lower GPU clock than at 1080p.

**Saves: Export Save and Import / Restore Save**
- **Saves → Export and restore a save**: for each edition, **Export Save** copies that edition's save and its backups
  to any folder you choose, in a new folder `CTR-port-Save-Backup-<date>` with a manifest (edition, date, app version,
  every file's size and SHA-256). Every copy is read back and compared.
- **Import / Restore Save** reads such a folder, checks every file, refuses a backup of the other edition or a damaged,
  incomplete or unknown one, and shows its details before asking you. Your current save is backed up first (as a manual
  backup on the same page), and if anything fails your previous save stays.
- The earlier **Export saves to a folder…** (everything at once) is still there. Its folders cannot be restored with
  the new button (they have no manifest).

**Fixes**
- Arabic: the test save path was shown garbled; the European edition was described as "untested".
- Game setup no longer says the app holds an internal copy when the game runs from its own folder and no copy exists.

**Tested**
- On the REDMAGIC 9 Pro: the European edition from its own folder at 1080p (30 FPS, no crash in the race intro) and at
  720p (a test build with the same code), Button Toggle, the 13-language picker and the Arabic layout, and moving both
  editions into `game/CTR-Port/US` and `EU` with the app recognising them.
- This build, installed over 0.9.0-beta on the same phone: settings, saves, mods and game folders kept (112 files
  identical); the new icon on the home screen; Export Save (USA: 37 files, every fingerprint matched again on the phone);
  Import / Restore Save refusing the USA backup for the European edition and showing a valid backup's details (not
  restored). Also covered by automated tests (43 save checks, 21 European resolution checks).

**Known limitations**
- Europe is still **experimental** (one phone). The eleven partial languages show English for instructions and errors;
  **Exit Game** in the pause menu is always English. Long sessions (over 30 minutes) are not tested with this build.

## 0.9.0-beta (2026-12-20), public beta (community testing build)

The first release since 0.8.3-beta. It brings the launcher work done since then. **This is a community testing build,
not a stable release.**

**Name and languages**
- The app is now called **CTR port** on the home screen, with a new original icon (no game art). The package
  (`dev.ctrnf.testapp`), the app's folders, saves and settings are unchanged, so it installs over 0.8.x.
- **13 interface languages**, listed by their own names in the order of their English names: Arabic, Chinese
  (Simplified), Chinese (Traditional), English, French, German, Italian, Japanese, Korean, Polish, Portuguese,
  Russian, Spanish. Choose with **🌐** (top right) or **Settings → Language**; the first start follows the phone.
  Arabic is right to left, the rest left to right.
- Arabic and English are complete. The other eleven are **partial** (marked so in the picker): interface names are
  translated (AI-drafted, not yet reviewed by native speakers), while instructions and error messages stay in English
  until reviewed. Coverage: [tools/i18n/REPORT.md](../../tools/i18n/REPORT.md).

**Game setup and game folders**
- A **Game setup** page: the game's state step by step (files, executable fingerprint, boot files, optional packages,
  GPU driver, shader cache), each with the button that fixes it.
- **The game runs from its own folder**, read in place through Android's folder access: nothing is copied and the
  folder is never written to. Copying into the app is still possible.
- **Edition folders:** one place each for USA and Europe, with a recommended layout `game/CTR-Port/US` and
  `game/CTR-Port/EU`. Editions are recognised from the game's files (`param.sfo` and the `eboot.bin` fingerprint),
  never from folder names, and one edition is never used in place of the other. A folder is kept only after its files
  are checked. Existing setups keep working and are filed under their edition automatically; no folder is moved,
  created or deleted.
- **Import boot files from a folder…**, and the boot files are checked against the executable they were made for.

**Touch controls**
- **Button Toggle:** one touch button with two functions (default ✕ and D-pad ▼, any pair can be chosen), switched
  with a small **⇄** control: **Tap to toggle** or **Hold to switch**, with a chosen default. The button shows its
  current function and turns amber for the second one. A press keeps its function until the finger lifts, and
  everything is released on the ☰ menu, focus loss or background, so no input stays stuck. Off by default; older
  layouts open unchanged.

**Saves**
- **Export saves to a folder…** copies the main save, its backups and the mods' saves to a folder you choose, with
  `SHA256SUMS.txt`; every copy is read back and compared. Nothing is replaced.

**Fixes**
- The slow-frame GPU diagnostic no longer crashes the game: it used to read a kind of GPU sync object that the
  Adreno driver cannot report, and a single long GPU wait (for example on the first run) could end the session.

**Tested**
- On a REDMAGIC 9 Pro (Android 16) only. Tested there: reading the game from its folder (the European copy), the folder
  permission across a reboot and its recovery after a moved folder, save export (86 files, all hashes matched on a
  PC), and the GPU diagnostic fix in a USA race (29.6 FPS mean, no crash).
- Tested **offline only** (automated tests, not yet on a phone): the 13 languages and right-to-left layout, Button
  Toggle, the edition folders and their migration, and the new name and icon.

**Known limitations**
- Europe (CUSA14876) is still **experimental**: it runs at 1080p only (about 16–23 FPS in races), because the 720p
  package exists for the USA executable only.
- The eleven partial languages show English for instructions and error messages. The in-game pause item **Exit Game**
  is always in English.
- The app cannot see the game's own pause screen, so Button Toggle keeps its current function there (it resets on the
  app's ☰ menu).
- Long play sessions (over 30 minutes of real racing) have not been tested with this build.

## 0.8.3-beta (2026-12-15), public beta

Launcher touch fixes:
- The side menu keeps its scroll position when you pick a page. It used to jump back to the top, so the items moved
  under your finger and the next tap could land on another item.
- Taps that come while a page is being rebuilt or scrolled are ignored (less than half a second). This covers
  **PLAY**, the side menu and the mod switches, so a tap meant for something else no longer starts the game or
  changes a mod.
- Turning a mod **on** asks you to confirm (**Turn on** / **Cancel**). Turning it off is still one tap.

Nothing else changed: the game, settings, saves, mods and drivers are as in 0.8.2-beta.

## 0.8.2-beta (2026-12-15), public beta

Fixes to the app updates:
- A downloaded update is now removed only after it is installed (when the installed app is that version or newer).
  If you cancel at Android's confirmation, the file is kept and **About → Install the downloaded file** still works
  after the app restarts. (0.8.1-beta removed it at every start.) Unfinished downloads are removed.
- Android always asks you to confirm an update, also when this app installed the current version.

Nothing else changed: the game, settings, saves, mods and drivers are as in 0.8.1-beta.

## 0.8.1-beta (2026-12-15), public beta

Fixes to the app updates of 0.8-beta:
- A downloaded update is no longer left behind in the app's cache (7.4 MB) after it is installed: it is removed the
  next time the app starts. A new install always downloads and checks the file again.
- The update window no longer closes when you touch beside it. Close it with **Later** or Back.

Nothing else changed: the game, settings, saves, mods and drivers are as in 0.8-beta.

## 0.8-beta (2026-12-15), public beta

**Language**
- The launcher, the touch controls editor and the in-game menu are in **English or Arabic**:
  - one button switches the language;
  - Arabic is laid out right to left, English left to right;
  - the choice is saved and kept by Restore Defaults.

**App updates**
- New **About** page: installed version, latest version (Beta or Stable as published), update status, **Check for
  Updates**.
- A light check at start (it can be turned off). When a newer version exists: **Update Now / Later / Release Notes**.
- Downloads come only from this repository's GitHub Releases, with progress and Cancel. Each download is checked for:
  - size;
  - SHA-256 (`update.json` / `SHA256SUMS.txt`);
  - package name;
  - a newer version code;
  - Android version;
  - the signing key.
- Installed through Android's own installer, with your confirmation. Never automatic; never a downgrade; settings,
  saves, mods and drivers are kept. Offline, the launcher opens normally.
- New permissions: internet and network state (updates only), and "install packages" (to hand the update to Android's
  installer).

**In the game**
- **👆 Hide controls** at the top centre hides the touch controls; the gamepad keeps working, ☰ stays. Remembered.
- **Device indicators**:
  - FPS, device (surface), battery, CPU and GPU temperatures, RAM, the game's memory;
  - real readings only, N/A when a sensor can't be read;
  - coloured green / white / orange / red, with limits taken from the phone's own thermal trip points, and hysteresis;
  - tap them for the legend; turn them off in Settings → Performance.

**Region**
- The Play page says how the region was detected: `param.sfo`, plus the executable's SHA-256 for USA 1.21.
- **Change region…** sets it by hand when the files don't say. A manual choice never overrides files that name a known
  edition.

**Docs**
- New guides in English and Arabic: Mods, Graphics settings, Touch controls, GPU driver installation.

## 0.7-beta (2026-12-15), public beta

**Launcher**
- New launcher with side navigation (a rail on wide screens, a drawer on narrow ones) and nine pages: Play, Settings,
  Online, Gamepad, Mods, Saves, DLC, Achievements, Tools. Portrait and landscape, phone and tablet.
- Play page: game status, version, region, boot files, GPU driver, graphics, display, mods, controls, frame pacing,
  a big PLAY button, and a collapsible run log.

**Game versions**
- The game's region and version are read from its `param.sfo` (USA CUSA13795 / Europe CUSA14876).
- Europe is accepted as experimental. Resolution patches, the no-motion-blur patch and mods are refused for it, with the
  reason shown. `make_packages.py` also refuses non-USA games.

**New features**
- Gamepad (Bluetooth/USB): detection, live button test, remapping (`settings/gamepad.properties`), Home/Mode opens the
  pause menu, and touch controls hide while the gamepad is in use.
- Saves: list per edition and slot, manual backup, restore with an automatic safety backup. No mixing between editions,
  no conversion.
- DLC: what `content.bin` records (read-only).
- Achievements: the real unlocked trophies (all 48 listed).
- Tools: diagnostics and report export (no personal data), file verification with the `eboot.bin` SHA-256, logs, driver
  info, shader cache size and delete, licences.
- App crashes are saved to `files/crash.txt`.

**Fixes**
- nubia/REDMAGIC: a crash ("has stopped") caused by the phone's own game assistant when the screen rotates is caught and
  ignored.

**Release**
- Signed with the project's release key, using key rotation from the 0.6 key, so it updates in place over 0.5/0.6.
- Licence notices in the app (Tools → Licences) and the repository. The full corresponding source is attached to the
  release.

**Unchanged and checked:** frame pacing v2 (default), the Saver 900p preset, Turnip driver import with automatic
fallback, display modes (Fit/Stretch/Crop/Integer/Custom aspect), the touch layout editor, Exit Game, Restore Defaults,
mods.

## 0.6-test (2026-12-15)

Display modes, GPU driver import and fallback, touch layout editor, Exit Game, Restore Defaults, Saver 900p preset,
performance panel. See [release/v0.6-test/CHANGELOG.md](../../release/v0.6-test/CHANGELOG.md) (Arabic).
