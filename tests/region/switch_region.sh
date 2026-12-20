#!/usr/bin/env bash
# switch_region.sh us|eu|status: choose which edition the phone's test app runs, by renaming folders in its external files
# folder (one filesystem, so each rename is instant and nothing is copied or deleted).
#
#   game/ boot/                    the active edition (what the app and the loader read)
#   game-CUSA13795/ boot-CUSA13795/ the USA edition while Europe is active
#   game-CUSA14876/ boot-CUSA14876/ the European edition while the USA one is active
#
# Saves and trophies need no switching: the loader keeps them per title (savedata/1/<TITLE_ID>/, trophies/<TITLE_ID>/).
# Refuses to run while the game process is alive, and checks each folder's sce_sys/param.sfo before and after.
# Usage: ADB=/path/to/adb bash tests/region/switch_region.sh status
set -euo pipefail
export MSYS_NO_PATHCONV=1
ADB=${ADB:-adb}
F=/sdcard/Android/data/dev.ctrnf.testapp/files
want=${1:-status}
s() { "$ADB" shell "$@" | tr -d '\r'; }
title() { s "if [ -f $F/$1/sce_sys/param.sfo ]; then grep -a -o -m1 'CUSA1[0-9]*' $F/$1/sce_sys/param.sfo | head -1; fi"; }
exists() { [ "$(s "[ -e $F/$1 ] && echo y || true")" = y ]; }

active=$(title game)
echo "active game/: ${active:-none}"
for d in game-CUSA13795 game-CUSA14876 boot-CUSA13795 boot-CUSA14876; do exists $d && echo "parked: $d"; done
[ "$want" = status ] && exit 0
case $want in us) target=CUSA13795 other=CUSA14876 ;; eu) target=CUSA14876 other=CUSA13795 ;; *) echo "us, eu or status" >&2; exit 2 ;; esac
[ "$active" = "$target" ] && { echo "already $target"; exit 0; }
[ "$active" = "$other" ] || { echo "game/ is not a known edition (${active:-none}): not touching it" >&2; exit 1; }
if s "pidof liboctr.so >/dev/null && echo running || true" | grep -q running; then echo "the game is running: exit it first" >&2; exit 1; fi
[ "$(title game-$target)" = "$target" ] || { echo "game-$target/ missing or not $target" >&2; exit 1; }
exists boot-$target || { echo "boot-$target/ missing" >&2; exit 1; }
for d in game-$other boot-$other; do exists $d && { echo "$d already exists: not overwriting" >&2; exit 1; }; done
s "cd $F && mv game game-$other && mv boot boot-$other && mv game-$target game && mv boot-$target boot"
[ "$(title game)" = "$target" ] && [ "$(title game-$other)" = "$other" ] || { echo "check failed after renaming: inspect $F by hand" >&2; exit 1; }
echo "active game/: $target (the other edition is parked as game-$other/, boot-$other/)"
