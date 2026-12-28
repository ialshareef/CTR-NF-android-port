#!/usr/bin/env bash
# lan-test.sh LIBBBNET.SO : the room server on this computer (WSL), two players through the loader's own network code. No game.
R=$(cd "$(dirname "$0")/../.." && pwd); W=$(mktemp -d); trap 'kill $H 2>/dev/null; rm -rf "$W"' EXIT
IFS=/ read -r IP N <<< "$(ip -4 -o addr show eth0 | awk '{print $4}')"
mkdir -p "$W/c" "$W/work"; javac --release 11 -d "$W/c" "$R"/port/app/Lan*.java "$R"/tests/wifi/LanHost.java "$R"/port/app/{MiniJson,Quality}.java 2>&1 | grep -v warning
java -Dlan.hold=3000 -Dphones=mp_test_c -cp "$W/c" dev.ctrnf.testapp.LanHost "$IP" "$N" "$W" usa mp_host trace < /dev/null > "$W/host.txt" 2>&1 & H=$!
for i in $(seq 50); do [ -f "$W/room.properties" ] && break; sleep .1; done
LAN_HOLD=3 LAN_PHONE=1 timeout 60 python3 -u "$R/tests/wifi/lan_test.py" "$IP" "$1" "$W/key.pem" "$W/work" > "$W/run.txt" 2>&1; E=$?
grep -E "^(PASS|FAIL|[0-9]+ of|Trace|  File|[A-Za-z]*Error)" "$W/run.txt"; echo "--- server"; tail -25 "$W/host.txt"; exit $E
