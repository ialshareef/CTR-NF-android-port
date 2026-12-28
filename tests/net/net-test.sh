#!/usr/bin/env bash
# net-test.sh LIBBBNET.SO [DELAY_MS JITTER_MS LOSS_PERCENT] : internet rooms on one computer (Linux, as root). Every "phone" is a network
# namespace of its own, and only the relay joins them. 1: lan_test.py, its players at a guest's, the server at the host's.
# 2: three phones sending to each other as the game does. 3: one connection kept while lines break (StreamTest). No game and no internet.
R=$(cd "$(dirname "$0")/../.." && pwd); W=$(mktemp -d); N=t$$; LIB=$1; D=${2:-0}; J=${3:-0}; L=${4:-0}; S=$(head -c16 /dev/urandom | od -An -tx1 | tr -d ' \n')
end() { kill $(jobs -p) 2>/dev/null; for n in r a b c d e h k; do ip netns pids $N$n 2>/dev/null | xargs -r kill 2>/dev/null; ip netns del $N$n 2>/dev/null; done; rm -rf "$W"; }; trap end EXIT
mkdir -p "$W/c" "$W/work"; javac --release 11 -d "$W/c" "$R"/port/app/Lan*.java "$R"/port/app/MiniJson.java "$R"/port/app/{RelayLink,DirectPath,Quality}.java "$R"/tests/wifi/LanHost.java "$R"/tests/net/{NetPlayer,TestRelay,DirectTest,StreamTest}.java 2>&1 | grep -v warning
ip netns add ${N}r; ip -n ${N}r link set lo up; ip -n ${N}r link add br0 type bridge; ip -n ${N}r addr add 10.9.0.1/24 dev br0; ip -n ${N}r link set br0 up; i=2
for n in a b c d e h k; do ip netns add $N$n; ip -n $N$n link set lo up; ip link add v$n netns $N$n type veth peer name v$n netns ${N}r; ip -n ${N}r link set v$n master br0 up
  ip -n $N$n addr add 10.9.0.$i/24 dev v$n; ip -n $N$n link set v$n up; i=$((i+1))
  [ "$L" = 0 ] || { ip netns exec $N$n tc qdisc add dev v$n root netem loss $L% && ip netns exec ${N}r tc qdisc add dev v$n root netem loss $L%; } || echo "no netem here"; done
J1() { n=$1; shift; ip netns exec $N$n java -Xshare:auto -Dstun=${STUN:-none} -cp "$W/c" dev.ctrnf.testapp."$@"; }
J1 r TestRelay 9001 40 10 2500 > "$W/cut.txt" 2>&1 &
J1 r TestRelay 9002 40 10 0 4000 24000 > "$W/out.txt" 2>&1 &
J1 r TestRelay 9000 "$D" "$J" > "$W/relay.txt" 2>&1 & for i in $(seq 60); do [ "$(cat "$W"/{relay,cut,out}.txt 2>/dev/null | grep -c ready)" = 3 ] && break; sleep .1; done; U=ws://10.9.0.1:9000; E=0
( J1 d StreamTest ws://10.9.0.1:9001 $S host 30 go > "$W/s1" 2>&1 & sleep 2; J1 e StreamTest ws://10.9.0.1:9001 $S guest 30 go > "$W/s2" 2>&1; echo $? > "$W/e1" ) & T1=$!
( J1 h StreamTest ws://10.9.0.1:9002 $S host 40 end > "$W/s3" 2>&1 & sleep 2; J1 k StreamTest ws://10.9.0.1:9002 $S guest 34 end > "$W/s4" 2>&1; echo $? > "$W/e2" ) & T2=$!
echo "== three phones, $D+$J ms each way through the relay, loss $L%"
J1 a NetPlayer $U $S host 12 3 > "$W/1" 2>&1 & A=$!; sleep 1; J1 b NetPlayer $U $S guest 12 3 > "$W/2" 2>&1 & B=$!; J1 c NetPlayer $U $S guest 12 3 > "$W/3" 2>&1 & C=$!
wait $A || E=1; wait $B || E=1; wait $C || E=1; grep -hE "^player|Exception|lost|given" "$W"/[123]
echo "== the same, straight from phone to phone (one network, nobody to ask for the outside address)"; S3=${S:8}${S:0:8}; export STUN=10.9.0.99:3478
J1 a NetPlayer $U $S3 host 8 3 > "$W/4" 2>&1 & A=$!; sleep 1; J1 b NetPlayer $U $S3 guest 8 3 > "$W/5" 2>&1 & B=$!; J1 c NetPlayer $U $S3 guest 8 3 > "$W/6" 2>&1 & C=$!
wait $A || E=1; wait $B || E=1; wait $C || E=1; grep -hE "^player|Exception|direct" "$W"/[456]; grep -hE "^player.*straight 0," "$W"/[456] && E=1; unset STUN
echo "== the game's login, lobby, rooms and introductions through the relay"; S=${S:16}${S:0:16}
J1 a LanHost 127.77.0.1 24 "$W" usa mp_host trace < /dev/null > "$W/host.txt" 2>&1 & J1 a NetPlayer $U $S host 100 2 only > "$W/ha.txt" 2>&1 & sleep 1.5
J1 b NetPlayer $U $S guest 100 2 only > "$W/gb.txt" 2>&1 & sleep 1.5
ip netns exec ${N}b timeout 80 python3 -u "$R/tests/wifi/lan_test.py" 127.77.0.1 "$LIB" "$W/key.pem" "$W/work" > "$W/run.txt" 2>&1 || E=1
grep -E "^(FAIL|[0-9]+ of|Trace|  File|[A-Za-z]*Error)" "$W/run.txt"; echo "== the game's connection while lines break"; wait $T1 $T2; grep -hE "^(PASS|FAIL|silence)" "$W"/s[24]; grep -c "^cut" "$W/cut.txt"; [ "$(cat "$W/e1" "$W/e2" | tr -d '\n')" = 00 ] || { E=1; tail -n 8 "$W"/s[1234]; }
[ $E = 0 ] || { tail -n 4 "$W/host.txt" "$W/ha.txt" "$W/gb.txt"; }; exit $E
