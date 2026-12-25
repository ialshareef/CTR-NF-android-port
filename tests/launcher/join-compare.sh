#!/bin/bash
# The racers of several added mods in one registration, made by the app's code (ModRacers, ModArchive.write) and by OCTR's
# own racer_registry.py, compared byte for byte. Needs what the project does not have: real mods and your own game's folder.
# Usage: tests/launcher/join-compare.sh GAME_FOLDER OCTR_FOLDER UPDATE.pak=Racer[,Racer] [UPDATE.pak=Racer ...]
#   GAME_FOLDER: archives/update.pak and update2.pak; each mod: its update archive and the racers whose archives it brings
set -e -o pipefail
here=$(cd "$(dirname "$0")" && pwd)
jar=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/platforms/android-* 2>/dev/null | sort -V | tail -1)/android.jar
android=${BBA_ANDROID:-$HOME/Projects/ctr-bridge-build/bba/tools/android}
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir "$out/app"
javac -Xlint:-options --release 11 -cp "$jar" -d "$out/app" "$here"/../../port/app/*.java "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java" "$here/JoinCompare.java" 2>&1 | grep -v '^Note:' || true
game=$1; octr=$2; shift 2
cat > "$out/octr.py" <<'P2'
import sys
sys.dont_write_bytecode = True
from pathlib import Path
sys.path.insert(0, sys.argv[1] + '/scripts')
import racer_registry as R
mods = [a.rsplit('=', 1) for a in sys.argv[4:]]
merged, _ = R.merge(R.game_registration(sys.argv[2]), [(p, R.read_archive(p), [f'archives/driver{r}.pak' for r in n.split(',')]) for p, n in mods])
template = R.Archive(Path(mods[-1][0])); template.f.close()
R.write(sys.argv[3], merged, template)
P2
python3 -I "$out/octr.py" "$octr" "$game" "$out/octr.pak" "$@" & octr_job=$!
java -Xmx512m -cp "$out/app:$jar" dev.ctrnf.testapp.JoinCompare "$game" "$out/app.pak" "$@"
wait $octr_job
cmp "$out/app.pak" "$out/octr.pak" && echo "the same, $(stat -c %s "$out/app.pak") bytes"
