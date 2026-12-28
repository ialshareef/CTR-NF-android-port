# Tests of the RyuNET side

No connection to RyuNET, no game. On Linux with a JDK and python3, in a namespace without a network:

    javac -d OUT port/app/RyuNet.java port/app/MiniJson.java tests/ryunet/RyuNetRun.java
    unshare -rn bash -c "ip link set lo up; python3 tests/ryunet/ryunet_test.py PATCHED_OCTR OUT"

`ryunet_test.py` compares `RyuNet.java` with OCTR's own `run.py`, against a small stand-in for the server that knows only what
OCTR's public client shows. `../online-layer/nonet.c` is preloaded into the loader: it writes down and refuses every way out.
