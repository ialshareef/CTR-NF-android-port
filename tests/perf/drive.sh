#!/usr/bin/env bash
# drive.sh NAME [MODE WORDS...]: on a phone over adb (no root), start a race as race.sh does (Crash Cove), then drive
# the kart with held pad states ("pad" command: buttons plus analog stick, see port/app/Controls.java hold()), taking a
# screenshot inside every step: drive-NAME-NN-STEP.png. Steps from the file DRIVE_STEPS (default: the list below), one
# per line: "SECONDS WORDS..." (WORDS as the pad file takes them, e.g. "cross lx=0"; "-" for nothing held).
# BB_PERF=1 is always added: the commands go by broadcast, which does not pause the activity (a pause lets go of
# everything held). Thermal gates as in race.sh. Game log in run-NAME.log. ADB (default adb) from the environment.
# Needs the user's own game files on the phone, already set up in the app.
ADB=${ADB:-adb}; APP=dev.ctrnf.testapp; export MSYS_NO_PATHCONV=1
s() { "$ADB" shell "$@" </dev/null | tr -d '\r'; }
C() { "$ADB" shell am broadcast -a dev.ctrnf.testapp.COMMAND --es command "'$*'" >/dev/null 2>&1 </dev/null; }
P() { C "press $*"; }
shot() { "$ADB" exec-out screencap -p </dev/null > "$1"; }
ts() { s dumpsys thermalservice | grep -m1 "Thermal Status" | grep -o "[0-9]*$"; }
skin() { s 'dumpsys thermalservice | sed -n "/Current temperatures from HAL/,/Current cooling/p" | awk -F"[=,]" "\$4==3{print int(\$2*10)/10; exit}"'; }
SKIN_STOP=${SKIN_STOP:-55}
# The phone's own lock is left alone (no PIN, no stay-awake change): a locked phone or the app not in front ends the test.
front() { s dumpsys window | grep -m1 mCurrentFocus | grep -q "$APP" && ! s dumpsys window | grep -q "mDreamingLockscreen=true"; }
n=$1; shift
words="$* BB_PERF=1"
for i in $(seq 90); do [ "$(ts)" = 0 ] && break; echo "thermal status $(ts), waiting"; sleep 10; done
[ "$(ts)" = 0 ] || { echo "$n | not started: thermal status $(ts)"; exit 1; }
echo "$n start: thermal status $(ts), skin $(skin) C"
s am force-stop $APP; sleep 2
s am start -W -n $APP/.MainActivity --es mode "'game $words'" | grep -i "error"
sleep 45; P ms=120 cross      # title
sleep 5;  P ms=120 cross      # offline notice
sleep 3;  P ms=120 down       # Local Arcade
sleep 2;  P ms=120 cross
sleep 4;  P ms=120 cross      # Single Race
sleep 4;  P ms=120 cross      # Crash Cove
sleep 4;  P ms=120 cross      # Confirm
sleep 5;  P ms=120 cross      # Ready
sleep ${RACE_WAIT:-40};   # Ready > track intro > countdown: the start lights go out about 40 s after Ready
 shot drive-$n-00-ready.png
front || { echo "$n | stopped: the phone locked or the app is not in front; unlock it and run again"; C kill; exit 2; }
default_steps='3 cross
1.5 cross lx=0
2 cross
1.5 cross lx=255
2 cross
3 square
2 -'
i=0; stopped=
while read -r secs rest; do
  [ -z "$secs" ] && continue
  i=$((i + 1)); tag=$(printf "%02d" $i)-$(echo "${rest:--}" | tr ' =' '_-')
  [ "$rest" = "-" ] && rest=
  C "pad $rest"; echo "$(date +%T) step $tag: ${rest:-nothing} for $secs s"
  # screenshot from 1 s before the step's end (screencap takes about a second)
  half=$(awk -v s="$secs" 'BEGIN{print (s > 1.5 ? s - 1.2 : s / 2)}'); sleep "$half"; shot drive-$n-$tag.png
  sleep "$(awk -v s="$secs" -v h="$half" 'BEGIN{r = s - h - 1; print (r > 0 ? r : 0)}')"
  k=$(skin); if awk -v k="$k" -v c="$SKIN_STOP" 'BEGIN{exit !(k != "" && k >= c)}'; then stopped="skin $k C"; break; fi
  st=$(ts); if [ -n "$st" ] && (( st >= 2 )); then stopped="thermal status $st"; break; fi
done < <(if [ -n "${DRIVE_STEPS:-}" ]; then cat "$DRIVE_STEPS"; else echo "$default_steps"; fi)
C pad; sleep 1; shot drive-$n-end.png
C kill; sleep 5
s cat /sdcard/Android/data/$APP/files/game.log > run-$n.log
echo "$n | $words | steps $i | lost $(grep -c 'DEVICE_LOST\|Device lost' run-$n.log) | ended: $(grep -o 'ended with code [0-9]*' run-$n.log) ${stopped:+| STOPPED: $stopped} | end thermal $(ts) skin $(skin)"
