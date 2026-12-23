# Troubleshooting

**English** · [العربية](../ar/TROUBLESHOOTING.md)

| Problem | What to do |
|---|---|
| PLAY is grey | The button says why, and **Fix it: Game setup** opens the step to fix. **Settings → Files and shader cache** lists every file. |
| Game not detected (I copied it, but the app says "No game added yet") | The app looks for a folder holding **both** `eboot.bin` and `sce_sys/param.sfo`, up to three levels inside `Android/data/dev.ctrnf.testapp/files/` (any folder name: `game/`, `game/ctrnf/`, ...). Check that you copied the game folder itself, not an archive or a folder of folders four levels deep, and that the copy finished. Versions up to 0.8.3-beta looked only in `files/game/` itself, so a game in `files/game/ctrnf/` was not found there: move its contents up one level, or use a newer version. |
| "The game's eboot.bin is not in the game folder" | The folder has `sce_sys` but no `eboot.bin`: the dump is incomplete or the update was not merged into the base game. Copy the merged folder again. |
| "The boot files are not prepared yet" ("Boot file missing" in 1.0.0) | Press **Game setup → Prepare game files** ([installation, section 3](INSTALLATION.md#3-boot-resolution-and-mod-files)). In 1.0.0 they are made on a computer once, then **Import boot files from a folder…**. |
| "The game's files are encrypted, incomplete or damaged" | The copy is not a decrypted one, or a file was cut while copying. The app does not decrypt games. Copy the game again and compare the sizes. |
| "Missing from the game folder: sce_module/…" | The copy lacks the game's own modules. Copy the whole game folder, `sce_module/` included. |
| "The resolution files or the Unlock Everything mod could not be made" | Your executable is not one of the two known 1.21 ones, so the app does not write into places it does not recognise. The game runs at 1080p. |
| "The boot files were made for another copy of the game" | `boot.json` or OCTR's `manifest.json` names another executable (another edition, or another dump). Press **Prepare game files** in Game setup to make them from the game in use. |
| "Unsupported": another title or version | Only CTR Nitro-Fueled USA CUSA13795 (supported) and Europe CUSA14876 (experimental) with update **1.21 merged** (`APP_VER 01.21`) run. Merge update 1.21 into the base game on a computer, then copy again. |
| "Permission to read the game folder was lost" or "The game folder is no longer there (moved or deleted)" | The game runs from the folder you picked, and the app checks it before every start. Press **Fix it: pick the folder again…** in Game setup and pick the folder where it is now. Saves, boot files and settings are kept. Nothing in the folder was changed by the app. |
| "Not done: permission" or the picked folder cannot be read | Android lets the app read only the folder you pick. Pick the folder again (Game setup → Add Game: choose its folder…). Android does not let any app choose the storage root, `Download` itself, `Android/data` or `Android/obb`: keep the game in a folder of its own such as `Download/CTR` and choose that folder, or copy it into the app's folder by `adb`. |
| "Not done: … is not the European edition" (or USA) when choosing an edition folder | The folder's own files belong to the other edition, another version than 1.21, or no copy or more than one was found. The edition comes from `param.sfo` and the `eboot.bin` fingerprint, not from the folder name. Nothing was changed; choose the folder that holds that edition. |
| Part of the app is in English after choosing another language | Versions before 0.9.6-beta translated only buttons and names in eleven languages; update the app. Licences, the run log, trophy names and other people's mods stay as written ([details](USER_GUIDE.md#languages)). |
| A button stays pressed | It is set to **Toggle Hold**: amber with a closed lock means held. Tap it again, or **OFF**. To make it a normal button: editor → touch it → **Normal**. See [Toggle Hold](TOUCH_CONTROLS.md) |
| PLAY waits a few seconds ("Checking the game folder…") | Before each start the app checks the picked folder and lists it for the emulator. Normally a few seconds. Much longer on a memory card: try **Measure reading speed from the folder** (Settings → Files and shader cache); if reading from the folder is clearly slower than you can accept, the optional copy into the app is there. |
| "Not enough storage" (optional copy only) | The copy into the app needs the game's size (about 23 GB) plus 256 MB free. Playing from the picked folder needs no copy. Free space and press **Continue the copy**: what is already copied is kept. |
| The copy stopped (app closed, phone restarted) | Open Game setup: **Continue the copy** goes on without copying again what is done. If the source folder is gone, pick it again. A folder with `.ctrnf-importing` is never used until complete. |
| "The resolution files are not prepared yet" | The optional graphics packages are missing: the game runs at 1080p. Press **Prepare game files** in Game setup. |
| "Region not detected" | `param.sfo` has a title ID the app does not know. Check that it is CTR Nitro-Fueled, then use **Change region…** on the Play page to choose USA or Europe by hand. |
| "Update check unavailable" | No internet, or GitHub can't be reached. The game is not affected. Try **Settings → Check for Updates** later. |
| Update: "SHA-256 does not match" or "signature differs" | The download is damaged or not the official file. Nothing was installed. Try again; if it repeats, download from the Releases page and check `SHA256SUMS.txt`. |
| Update: Android asks to "allow from this source" | Android needs your permission once for this app to install its update. Allow it, come back, tap **Install the downloaded file**. |
| Black screen after PLAY | The first start takes about 40 s. If it stays black, the end screen shows the reason; press **Copy log**. If you chose another driver, go back to the bundled Turnip (Graphics → GPU Driver Manager). |
| Black screen or wrong graphics after a driver change | The app goes back to the bundled driver when another one fails at start. If graphics are wrong, delete the shader cache (**Settings → Files and shader cache**) and use the bundled driver. |
| A mod shows as refused | It was built for another executable or edition. The reason is shown. For *Unlock Everything*, press **Prepare game files** in Game setup. |
| Phone gets hot / FPS drops after a while | Use **Saver 900p** (26 % less power and 37 % slower heating than 1080p in our test) or Performance 720p. Remove the case, avoid charging while playing. Don't play while the phone is very hot. |
| Stutter | Keep **Frame pacing** on (Graphics → Smoothness). It is the default. |
| Short pauses in the first races | The shader cache is being built: a new effect is compiled the first time it appears. It is kept per edition (Game setup shows its size) and the pauses get rarer. It is rebuilt by itself after an app update that changes its format. Don't delete it unless graphics are wrong. |
| The game ends before the picture with an imported driver | The app marks that driver "failed" and goes back to the bundled Turnip by itself. See [driver installation](DRIVER_INSTALLATION.md). |
| Gamepad does nothing | Open **Controls → Gamepad**: is it listed? Press buttons in **Button test**. Touch the screen to bring back touch controls. |
| App closes ("has stopped") | Send `files/crash.txt` (**Settings → Run log and diagnostics**). On nubia/REDMAGIC phones, a known crash in the phone's own game assistant during rotation is caught and ignored; it is logged as such. |
| Saves disappeared after reinstall | Uninstalling deletes `Android/data/dev.ctrnf.testapp`. Always update by installing over the old version. Restore from a copy of `save-backups/` if you made one. |
| "App not installed" when updating | Your installed version was signed with another key (for example a build you made yourself). Back up `files/` (game, boot, save-backups) to a computer, uninstall, install, copy back. |

Still stuck? Open an issue with the [feedback form](BETA_TESTING.md#feedback-form).
