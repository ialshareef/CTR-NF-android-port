# Release signing

**English** · [العربية](../ar/SIGNING.md)

- **0.5 and 0.6** were signed with a development (debug) key, `CN=Android Debug`, certificate SHA-256
  `3E:F4:2D:D6:67:57:5F:F9:47:12:06:44:42:D8:90:2D:07:65:A3:D9:0E:42:74:60:F1:12:11:88:94:16:D4:FC`.
- **From 0.7-beta** releases are signed with the project's release key, `CN=CTR NF Android Port`, certificate SHA-256
  `52:5F:C2:01:C6:8C:81:E0:28:80:A2:16:B9:3B:9E:7C:67:23:1C:18:05:6B:6C:DA:CD:B5:35:4D:23:18:52:9B` (RSA 4096, valid
  until 2076).

The APK uses **APK Signature Scheme v3 key rotation**: it carries a signed lineage from the debug key to the release key.
Android 11+ (the app's minimum) accepts it as an update over 0.5/0.6, with no uninstall and no data loss. Tested: 0.6 →
0.7 on Android 16, with settings, game files and saves kept and `firstInstallTime` unchanged.

Check an APK: `apksigner verify --print-certs CTR-NF-Android-0.7-beta.apk` should show the release certificate above,
and `apksigner lineage --in CTR-NF-Android-0.7-beta.apk --print-certs` shows both keys.

## For maintainers

- The release key, its password file and the lineage are **never in this repository**. `.gitignore` blocks `*.p12`,
  `*.keystore`, `*.jks`, `password.txt` and `lineage-*.bin`. They are kept in a private folder on the build machine, with a
  second backup copy and checksums. Keep an offline copy as well: losing the key means future versions can't update
  existing installs.
- Build a release: `CTRNF_RELEASE_DIR=<private folder> port/app/build.sh …`. The folder holds `release.p12`,
  `password.txt`, `debug.keystore` and `lineage-debug-to-release.bin`.
- Don't change or rotate the key again unless there is a real reason (for example a compromise). If you must, extend the
  lineage with `apksigner rotate`. Never start from a new key, because installs could no longer update.
