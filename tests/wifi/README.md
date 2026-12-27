# Tests of the Wi-Fi rooms

No game is needed. On Linux with a JDK and an Android SDK platform:
- `lan-test.sh LIBBBNET.SO`: the room server and two players through OCTR's own network code (`lan_test.py`).
- `WifiTest`, `QrTest`: joining, refusals, lost connections, the QR code. Compile them with `port/app/*.java`.
- `fakes/`: small stand-ins for Android classes, for `SessionTest`.
- `LanHost`, `pc_key.py`, `lan_guest.py`, `overrides.py`: a room on a computer, and a computer as a guest, for development.
