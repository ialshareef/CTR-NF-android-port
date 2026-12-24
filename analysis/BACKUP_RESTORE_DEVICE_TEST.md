# Backup and restore on the phone, with a made-up save (2026-12-24)

App 1.2.1-test1 (code 26), already installed. Android 16, Adreno 750. Started with the test folder `files/qa-saves`; its backups go to `files/save-backups/test`.
Neither folder existed before, and both are deleted. The game was not started. Thermal status 0, battery 22.6 °C at most.

| Test | How | Result |
|---|---|---|
| Backup | button in the app | 3 files identical, live save unchanged |
| Restore | live save changed first (a file edited, one removed, one added) | save = version 1; safety backup = version 2; other slot and other edition unchanged |
| Interrupted restore | app killed (`am force-stop`) while copying, 7,274,496 of 52,428,800 bytes into a file | live save intact; the half copy is removed at the next opening |
| State between the two renames | folders arranged by hand, then the app opened | previous save back |
| The same with an empty folder in place | arranged by hand | previous save back |
| Slot left by versions up to 1.2.0 | arranged by hand | previous slot back |
| New save in place, old one not yet removed | arranged by hand | new save kept, old copy removed |
| Empty backup | restore button | "The backup is empty", nothing changed |
| Backup with a file that cannot be read | restore button | error shown, nothing changed, no leftovers |
| Normal restore after the failures | restore button | save = version 1 |

After the clean-up the 43 other files under `files/` had the same names, sizes and times as before (their contents were not opened).

Not covered: a real power cut (a killed app is not the same: the storage's own cache survives), a full storage, Export / Import through the folder picker, Arabic.
The main save is in the app's private storage, which adb cannot read, so it was not compared. The app ran only on the test folder throughout.

The comparison of the Europe folder in the four arranged states first printed FAIL: a mistake in the check script (a pipe read more than once). Repeated on the same recorded snapshots, it passed.

## Recorded files (SHA-256, size, name)

```
== S0 created 11:59:30
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
```

```
== S1 after backup of CUSA13795/QA1 12:02:15
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
```

```
== S2 before restore (live = version 2) 12:02:25
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 qa-saves/savedata/1/CUSA13795/QA1/new-in-v2.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
```

```
== S3 after restore 12:02:58
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
```

```
== S4 before interrupted restore 12:03:19
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
3521dd679c40de0787ce08c89a595c6b0082959a5adf4718358bb36fbe41e8ab 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler1.bin
cd6b9ec937c4984f6c02c0f5011329352418d29c7d07a88784278d6859740f57 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler2.bin
703facd92371dd23bacf7f4cf8f7899ac376e1cdabda3bea59e70cc22dc3dc28 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler3.bin
e294c60cbe800734495d764a822e0b272eacc001cfefe7751ecfef6e8cafa36f 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler4.bin
b60274b4ea6c14204455a3439c6184488e0bdc9ae422713709963c5c49213173 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler5.bin
9cc160368b0181881a5848499aa2dd6fb1d26a99ca4190afc8d710483e2680de 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler6.bin
77311991f2d3f60906e5ac67e24c9d61bd18a137eec777735ba0c145b02f2430 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler7.bin
f5bd872b157f1316e3e03c4c04ecc470104d2ef06fb6574c6db3ed85806ed444 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler8.bin
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
```

```
== S5 right after the kill 12:03:30
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795.restoring/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795.restoring/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795.restoring/QA1/sub/more.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795.restoring/QA2/SYS-DATA.sav
3521dd679c40de0787ce08c89a595c6b0082959a5adf4718358bb36fbe41e8ab 52428800 qa-saves/savedata/1/CUSA13795.restoring/QA2/filler1.bin
cd6b9ec937c4984f6c02c0f5011329352418d29c7d07a88784278d6859740f57 52428800 qa-saves/savedata/1/CUSA13795.restoring/QA2/filler2.bin
703facd92371dd23bacf7f4cf8f7899ac376e1cdabda3bea59e70cc22dc3dc28 52428800 qa-saves/savedata/1/CUSA13795.restoring/QA2/filler3.bin
631e40f3111b0a097d644d2a5e6d51956f830c25ac999448e6a5354b6469c4fb 7274496 qa-saves/savedata/1/CUSA13795.restoring/QA2/filler4.bin
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795.restoring/QA2/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
3521dd679c40de0787ce08c89a595c6b0082959a5adf4718358bb36fbe41e8ab 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler1.bin
cd6b9ec937c4984f6c02c0f5011329352418d29c7d07a88784278d6859740f57 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler2.bin
703facd92371dd23bacf7f4cf8f7899ac376e1cdabda3bea59e70cc22dc3dc28 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler3.bin
e294c60cbe800734495d764a822e0b272eacc001cfefe7751ecfef6e8cafa36f 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler4.bin
b60274b4ea6c14204455a3439c6184488e0bdc9ae422713709963c5c49213173 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler5.bin
9cc160368b0181881a5848499aa2dd6fb1d26a99ca4190afc8d710483e2680de 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler6.bin
77311991f2d3f60906e5ac67e24c9d61bd18a137eec777735ba0c145b02f2430 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler7.bin
f5bd872b157f1316e3e03c4c04ecc470104d2ef06fb6574c6db3ed85806ed444 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler8.bin
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== S6 after reopening 12:03:37
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
3521dd679c40de0787ce08c89a595c6b0082959a5adf4718358bb36fbe41e8ab 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler1.bin
cd6b9ec937c4984f6c02c0f5011329352418d29c7d07a88784278d6859740f57 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler2.bin
703facd92371dd23bacf7f4cf8f7899ac376e1cdabda3bea59e70cc22dc3dc28 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler3.bin
e294c60cbe800734495d764a822e0b272eacc001cfefe7751ecfef6e8cafa36f 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler4.bin
b60274b4ea6c14204455a3439c6184488e0bdc9ae422713709963c5c49213173 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler5.bin
9cc160368b0181881a5848499aa2dd6fb1d26a99ca4190afc8d710483e2680de 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler6.bin
77311991f2d3f60906e5ac67e24c9d61bd18a137eec777735ba0c145b02f2430 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler7.bin
f5bd872b157f1316e3e03c4c04ecc470104d2ef06fb6574c6db3ed85806ed444 52428800 qa-saves/savedata/1/CUSA13795/QA2/filler8.bin
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== S7 base 12:03:51
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== A-between-renames before 12:03:52
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795.old/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795.old/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795.old/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795.old/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795.old/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795.old/QA2/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795.restoring/QA1.sce_sys/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 qa-saves/savedata/1/CUSA13795.restoring/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795.restoring/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795.restoring/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795.restoring/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795.restoring/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== A-between-renames after 12:03:56
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== B-empty-folder-in-place before 12:04:00
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795.old/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795.old/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795.old/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795.old/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795.old/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795.old/QA2/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795.restoring/QA1.sce_sys/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 qa-saves/savedata/1/CUSA13795.restoring/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795.restoring/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795.restoring/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795.restoring/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795.restoring/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== B-empty-folder-in-place after 12:04:04
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== C-old-style-slot before 12:04:07
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1.old/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1.old/sub/more.bin
741cda0b2efdfdda8840c4c82053a226d6d6d881b8c4311ba1f2c3ba16804d56 5 qa-saves/savedata/1/CUSA13795/QA1.restoring/SYS-DATA.sav
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== C-old-style-slot after 12:04:11
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== D-after-swap-old-not-removed before 12:04:15
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795.old/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795.old/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795.old/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795.old/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795.old/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795.old/QA2/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== D-after-swap-old-not-removed after 12:04:20
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
```

```
== S8 before failures 12:04:44
/system/bin/sh: can't open /sdcard/Android/data/dev.ctrnf.testapp/files/save-backups/test/CUSA13795/QA1-20990101-000000/data/zz/bad.bin: Permission denied
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
106675dc1490d5cdd6d1f0410731316ce93fc964c6cf6726e2b0d53e19688feb 5 save-backups/test/CUSA13795/QA1-20990101-000000/data/SYS-DATA.sav
 7 save-backups/test/CUSA13795/QA1-20990101-000000/data/zz/bad.bin
01a60e35df88d8b49546cb3f8f4ba4f406870f9b8e1f394c9d48ab73548d748d 2 save-backups/test/CUSA13795/QA1-20990101-000000/meta/param.bin
```

```
== after 20990102-000000 12:05:02
/system/bin/sh: can't open /sdcard/Android/data/dev.ctrnf.testapp/files/save-backups/test/CUSA13795/QA1-20990101-000000/data/zz/bad.bin: Permission denied
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
106675dc1490d5cdd6d1f0410731316ce93fc964c6cf6726e2b0d53e19688feb 5 save-backups/test/CUSA13795/QA1-20990101-000000/data/SYS-DATA.sav
 7 save-backups/test/CUSA13795/QA1-20990101-000000/data/zz/bad.bin
01a60e35df88d8b49546cb3f8f4ba4f406870f9b8e1f394c9d48ab73548d748d 2 save-backups/test/CUSA13795/QA1-20990101-000000/meta/param.bin
```

```
== after 20990101-000000 12:05:21
/system/bin/sh: can't open /sdcard/Android/data/dev.ctrnf.testapp/files/save-backups/test/CUSA13795/QA1-20990101-000000/data/zz/bad.bin: Permission denied
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 save-backups/test/CUSA13795/QA1-20261224-120517/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120517/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120517/meta/param.bin
106675dc1490d5cdd6d1f0410731316ce93fc964c6cf6726e2b0d53e19688feb 5 save-backups/test/CUSA13795/QA1-20990101-000000/data/SYS-DATA.sav
 7 save-backups/test/CUSA13795/QA1-20990101-000000/data/zz/bad.bin
01a60e35df88d8b49546cb3f8f4ba4f406870f9b8e1f394c9d48ab73548d748d 2 save-backups/test/CUSA13795/QA1-20990101-000000/meta/param.bin
```

```
== S9 good restore after failures 12:06:04
/system/bin/sh: can't open /sdcard/Android/data/dev.ctrnf.testapp/files/save-backups/test/CUSA13795/QA1-20990101-000000/data/zz/bad.bin: Permission denied
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 qa-saves/savedata/1/CUSA13795/QA1.sce_sys/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 qa-saves/savedata/1/CUSA13795/QA1/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 qa-saves/savedata/1/CUSA13795/QA1/sub/more.bin
e4a6b8ad57d3a2d6493efda9284710706ce6ba299b6bef6ed2bf91e6e9b74aff 35 qa-saves/savedata/1/CUSA13795/QA2.sce_sys/param.bin
19959125ecff2c03768a31f1e45fbe7274d8e3571c92f34e51c776f6e917d1ec 65566 qa-saves/savedata/1/CUSA13795/QA2/SYS-DATA.sav
b6b1931b52c7d2fb53b0843625372a716cd15cc90ad8a4deb355ed0308941797 5000 qa-saves/savedata/1/CUSA13795/QA2/sub/more.bin
75fc10301f36599350ed5567d3b302dc6baed805e4bcc6656b18341e0f8c60bd 35 qa-saves/savedata/1/CUSA14876/QA1.sce_sys/param.bin
c85107c21ae2e9d99d98838470d219fc68baf3ad6af034e31159403c33ae9910 65566 qa-saves/savedata/1/CUSA14876/QA1/SYS-DATA.sav
7dc51cb18594dc920a399130c58f74192614dfe91bdfcc0099c845e0dc34f3f3 5000 qa-saves/savedata/1/CUSA14876/QA1/sub/more.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120210/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120210/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120210/meta/param.bin
a50100e2175604e9a2730a4357e3299b5591d6904406e2513d18b2cc29ee844d 32784 save-backups/test/CUSA13795/QA1-20261224-120253/data/SYS-DATA.sav
f710918055cf4d5d6cda12f0ad0df1ae470649f90cd7e5a919e6aa69230ce952 3 save-backups/test/CUSA13795/QA1-20261224-120253/data/new-in-v2.bin
16da40d49288bcebb8ae46500c112d56e5f876d339d90a3dbfe27af2384028e8 8 save-backups/test/CUSA13795/QA1-20261224-120253/meta/param.bin
580aad0bfcec42bcda1e7be6428128fc03d48c8a18e6cafa867a8e5cf7b5800e 65566 save-backups/test/CUSA13795/QA1-20261224-120331/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120331/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120331/meta/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 save-backups/test/CUSA13795/QA1-20261224-120517/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120517/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120517/meta/param.bin
13f41dd4725a17f3b2e993cf9da18abc151b9d717fadc3424e1714d9444851a8 9 save-backups/test/CUSA13795/QA1-20261224-120600/data/SYS-DATA.sav
c0959273d1284f06f6e0cb72d4c2f0329e8a41b8ac8243a6d9b63032684ddc84 5000 save-backups/test/CUSA13795/QA1-20261224-120600/data/sub/more.bin
f754b54138c09aba32def38eaad871dc5d181d538e27e8c7b7415b0c0f586e1d 35 save-backups/test/CUSA13795/QA1-20261224-120600/meta/param.bin
106675dc1490d5cdd6d1f0410731316ce93fc964c6cf6726e2b0d53e19688feb 5 save-backups/test/CUSA13795/QA1-20990101-000000/data/SYS-DATA.sav
 7 save-backups/test/CUSA13795/QA1-20990101-000000/data/zz/bad.bin
01a60e35df88d8b49546cb3f8f4ba4f406870f9b8e1f394c9d48ab73548d748d 2 save-backups/test/CUSA13795/QA1-20990101-000000/meta/param.bin
```
