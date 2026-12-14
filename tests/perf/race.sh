#!/usr/bin/env bash
# race.sh NAME SECONDS [MODE WORDS...]: on a phone over adb (no root), start the test app's game, go Title >
# offline notice > Local Arcade > Single Race > Crash Cove > Confirm > Ready, then leave the race running SECONDS
# with no input (the kart stays at the start; the other racers race). Run from the folder that should get the files.
# Commands by broadcast when BB_PERF=1 is in the words (no pause per command), else by am start.
# With BB_PERF=1: adb-monitor.sh runs in parallel into mon-NAME/. Game log in run-NAME.log, screenshots race-NAME-*.png.
# ADB (default adb) from the environment. Needs the user's own game files on the phone, already set up in the app.
ADB=${ADB:-adb}; APP=dev.ctrnf.testapp; export MSYS_NO_PATHCONV=1
here=$(cd "$(dirname "$0")" && pwd)
s() { "$ADB" shell "$@" </dev/null | tr -d '\r'; }
start() { s am start -W -n $APP/.MainActivity "$@" | grep -i "error\|Status"; }
log() { s cat /sdcard/Android/data/$APP/files/game.log; }
shot() { "$ADB" exec-out screencap -p </dev/null > "$1"; }
n=$1; secs=$2; shift 2
perf=0; case " $* " in *" BB_PERF=1"*) perf=1;; esac
P() {
  if [ $perf = 1 ]; then "$ADB" shell am broadcast -a dev.ctrnf.testapp.COMMAND --es command "'press $*'" >/dev/null 2>&1
  else "$ADB" shell am start -n $APP/.MainActivity --es command "'press $*'" >/dev/null 2>&1; fi
}
# Thermal gate (the system's own thermal status, 0 none .. 6 shutdown): start only at 0 (waits up to 15 min);
# during the run stop the game and end the test at 2 (moderate) or above. Nothing about throttling is changed.
ts() { s dumpsys thermalservice | grep -m1 "Thermal Status" | grep -o "[0-9]*$"; }
# The thermal HAL's SKIN-typed sensor (type 3); its own severe threshold on this phone is 56.5 C (probe.txt).
skin() { s 'dumpsys thermalservice | sed -n "/Current temperatures from HAL/,/Current cooling/p" | awk -F"[=,]" "\$4==3{print int(\$2*10)/10; exit}"'; }
SKIN_STOP=${SKIN_STOP:-55}   # stop at this skin temperature: a margin under the HAL's 56.5 C
if [ -n "${COOL_SKIN:-}" ]; then  # optional: wait (game not running, app in front) until skin is under COOL_SKIN C
  for i in $(seq 180); do k=$(skin); awk -v k="$k" -v c="$COOL_SKIN" 'BEGIN{exit !(k != "" && k < c)}' && break; echo "skin $k C, cooling"; sleep 10; done
fi
for i in $(seq 90); do [ "$(ts)" = 0 ] && break; echo "thermal status $(ts), waiting"; sleep 10; done
[ "$(ts)" = 0 ] || { echo "$n | not started: thermal status $(ts)"; exit 1; }
echo "$n start: thermal status $(ts), skin $(skin) C, battery $(s dumpsys battery | grep -m1 " temperature:" | grep -o "[0-9]*$")"
s am force-stop $APP; sleep 2
start --es mode "'game $*'" >/dev/null
sleep 45; P ms=120 cross      # title
sleep 5;  P ms=120 cross      # offline notice
sleep 3;  P ms=120 down       # Local Arcade
sleep 2;  P ms=120 cross
sleep 4;  P ms=120 cross      # Single Race
sleep 4;  P ms=120 cross      # Crash Cove
sleep 4;  P ms=120 cross      # Confirm
sleep 5;  P ms=120 cross      # Ready
sleep 30; shot race-$n-start.png
if [ $perf = 1 ]; then
  ADB="$ADB" APP=$APP bash "$here/adb-monitor.sh" mon-$n "$secs" 2 60 > mon-$n.out 2>&1 &
  mon=$!
fi
end=$(( $(date +%s) + secs )); stopped=
while (( $(date +%s) < end )); do
  sleep 10; st=$(ts)
  if [ -n "$st" ] && (( st >= 2 )); then stopped="thermal status $st at $(( secs - (end - $(date +%s)) )) s"; echo "$n: $stopped, stopping"; break; fi
  k=$(skin); if awk -v k="$k" -v c="$SKIN_STOP" 'BEGIN{exit !(k != "" && k >= c)}'; then stopped="skin $k C at $(( secs - (end - $(date +%s)) )) s"; echo "$n: $stopped, stopping"; break; fi
done
shot race-$n-end.png
P_kill() { if [ $perf = 1 ]; then "$ADB" shell am broadcast -a dev.ctrnf.testapp.COMMAND --es command kill >/dev/null 2>&1
  else "$ADB" shell am start -n $APP/.MainActivity --es command kill >/dev/null 2>&1; fi; }
[ -n "$stopped" ] && [ $perf = 1 ] && kill $mon 2>/dev/null
[ $perf = 1 ] && wait $mon
P_kill; sleep 5
log > run-$n.log
fps=$(grep -o "Frame stats: [0-9.]* FPS" run-$n.log | tail -n $((secs / 5)) | sed 's/Frame stats: //; s/ FPS//' | awk '{n++; s+=$1; if(min==""||$1<min)min=$1} END{if(n) printf "%d windows avg %.2f min %.1f", n, s/n, min; else printf "0 windows"}')
worst=$(grep -o "worst frame [0-9.]* ms" run-$n.log | tail -n $((secs / 5)) | awk '{s+=$3; if($3>m)m=$3} END{if(NR) printf "worst-frame avg %.1f max %.1f ms", s/NR, m}')
usd=$(grep -o "GPU thread [0-9.]* us/draw" run-$n.log | tail -n $((secs / 5)) | awk '{s+=$3} END{if(NR) printf "%.2f us/draw", s/NR}')
echo "$n | $* | lost $(grep -c 'DEVICE_LOST\|Device lost' run-$n.log) | $fps | $worst | $usd | ended: $(grep -o 'ended with code [0-9]*' run-$n.log) ${stopped:+| STOPPED: $stopped} | end thermal $(ts) skin $(skin) battery $(s dumpsys battery | grep -m1 " temperature:" | grep -o "[0-9]*$")"
