# Troubleshooting

**English** · [العربية](../ar/TROUBLESHOOTING.md)

| Problem | What to do |
|---|---|
| PLAY is grey | The button says why. Common causes: `files/game/` missing or not v1.21 merged; a boot file missing (`boot/boot-linked.bin`, `import_names.txt`, `content.bin`). Check **Tools → File verification**. |
| "Region not detected" | `param.sfo` has a title ID the app does not know. Check that it is CTR Nitro-Fueled, then use **Change region…** on the Play page to choose USA or Europe by hand. |
| "Update check unavailable" | No internet, or GitHub can't be reached. The game is not affected. Try **About → Check for Updates** later. |
| Update: "SHA-256 does not match" or "signature differs" | The download is damaged or not the official file. Nothing was installed. Try again; if it repeats, download from the Releases page and check `SHA256SUMS.txt`. |
| Update: Android asks to "allow from this source" | Android needs your permission once for this app to install its update. Allow it, come back, tap **Install the downloaded file**. |
| Black screen after PLAY | The first start takes about 40 s. If it stays black, the end screen shows the reason; press **Copy log**. If you imported a driver, go back to the bundled Turnip (Settings → GPU driver). |
| Black screen or wrong graphics after a driver change | The app falls back to the bundled driver when the imported one fails at start. If graphics are wrong, delete the shader cache (**Tools → Shader cache**) and use the bundled driver. |
| A mod shows as refused | It was built for another executable or edition. The reason is shown. Rebuild the packages from your own `eboot.bin` with `tools/mods/make_packages.py`. |
| Phone gets hot / FPS drops after a while | Use **Saver 900p** (26 % less power and 37 % slower heating than 1080p in our test) or Performance 720p. Remove the case, avoid charging while playing. Don't play while the phone is very hot. |
| Stutter | Keep **Frame pacing** on (Settings → Performance). It is the default. |
| Gamepad does nothing | Check **Gamepad** page: is it listed? Press buttons in **Button test**. Touch the screen to bring back touch controls. |
| App closes ("has stopped") | Send `files/crash.txt` (**Tools → Logs**). On nubia/REDMAGIC phones, a known crash in the phone's own game assistant during rotation is caught and ignored; it is logged as such. |
| Saves disappeared after reinstall | Uninstalling deletes `Android/data/dev.ctrnf.testapp`. Always update by installing over the old version. Restore from a copy of `save-backups/` if you made one. |
| "App not installed" when updating | Your installed version was signed with another key (for example a build you made yourself). Back up `files/` (game, boot, save-backups) to a computer, uninstall, install, copy back. |

Still stuck? Open an issue with the [feedback form](BETA_TESTING.md#feedback-form).
