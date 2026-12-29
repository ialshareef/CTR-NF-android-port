# Tests of the RyuNET side

No connection to RyuNET, no game. On Linux with a JDK and python3, in a namespace without a network:

    javac -d OUT port/app/RyuNet.java port/app/MiniJson.java tests/ryunet/RyuNetRun.java
    unshare -rn bash -c "ip link set lo up; python3 tests/ryunet/ryunet_test.py PATCHED_OCTR OUT"

`ryunet_test.py` compares `RyuNet.java` with OCTR's own `run.py`, against a small stand-in for the server that knows only what
OCTR's public client shows. `../online-layer/nonet.c` is preloaded into the loader: it writes down and refuses every way out.

`start_test.py CLASSES OCTR GAME_FOLDER TITLE WORK_FOLDER RULES.json` makes a whole online start as `OnlineStart.java` joins it: the
server first (`stand_in.py`), then the files, with and without item rules. About a minute.

`friends_test.py LOADER LAYER.so BOOT_FOLDER HOLD.so WORK_FOLDER [CLASSES]` starts two players on this computer, each a loader with OCTR's own
online layer, against `friends_server.py`: search, request, accept, invite, join, a closed room, appearing offline, a message from the
server. The game's own code does not run (`friends_hold.c`, preloaded as HOLD.so). About 40 seconds.

`game_session.py` runs the whole game for one or two players on this computer, without a picture (`gpu_null.c` answers for the graphics
chip): the usage is at its top. Sign-in, friends, invitations, a private room and a race can be tried without a phone. It says nothing
about pictures, speed, heat or the bridge to ARM. A virtual machine's clock that is set back every half a minute is a good test: before
patch 0026 it threw the guest out of the room.

`content_test.py OCTR CLASSES GAME_FOLDER [PATCH_FOLDER]` compares the item rules (`ItemRules.java`) and the look at the mods
(`OnlineContent.java`) with OCTR's `item_rules.py` and `online_content.py`, on your own copy of the game, which is only read.
CLASSES: the app's classes with `ContentRun.java`, and `android.jar`.

`prep_test.py OCTR GAME_FOLDER EBOOT_ELF WORK_FOLDER [CASE...]` compares `port/online/prepare_online.py` with run.py's own lines:
every file and value that an online start gets (menus, playlist, Pack Tacho, item rules, Time Trial ghosts, code changes).
EBOOT_ELF is what OCTR's `scripts/prepare.py` writes. The cases `plain`, `season` and `rules` can run at the same time, each with
about 170 MB of memory and half a minute. `OnlinePrepRun.java` does the same through the app's `OnlinePrep.java`. The case
`picked` of `prep_test.py` reads the game as on a phone, where only the app may open the picked folder (`app0_files.py`); `app0_test.py` asks that file and the real functions the same questions, on any Python.

On a phone: a test build made with `ONLINE_PARTS` (`port/app/build.sh`), online play set up in the app
(Multiplayer > RyuNET: it fetches the files of `fetch.txt` from OCTR's repository), and the start words `game ONLINEFILES=1 LAYER=1 BB_PROGRESS_DIR=...` make the files on the phone (`OnlineStart.java`) and start the game with
them. No server is reached.
With `RYUNET=18353` too, the start first signs in to `stand_in.py` on the computer, over the cable (`adb reverse tcp:18353 tcp:18353`).
`friends_server.py 18353` instead of `stand_in.py` adds a made-up friend, for the page Friends and room in the quick panel.
`port/online/bundle.py` makes the folder of OCTR files that this needs; pictures and files in the game's formats are only listed.

On a phone: `port/online/prepare-python.sh` makes the small Python from python.org's Android package. Push it, the folder of
`bundle.py --all` and `eboot.elf` to a folder under `/data/local/tmp`, set `PYTHONHOME`, run `prepare_online.py` with a request, and
compare the files with the computer's. Files with paths or times in them (`*.cache-key`, `cup-files.map`, stamps) differ.
