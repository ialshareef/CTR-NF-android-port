#!/bin/bash
# The player's name from the app's rules (PlayerName.java) through the loader's own code to the game's question, on a
# Linux computer. No game files, no saves. Not a test of what the real game draws.
#   tests/player-name/run.sh OCTR_ANDROID_TREE [ATRAC9_DIR]
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
tree="$(cd "$1" && pwd)"
out="$(mktemp -d /tmp/ctrnf-name-XXXXXX)"
trap 'rm -rf "$out"' EXIT
cat > "$out/Names.java" <<'J'
package dev.ctrnf.testapp;
/** What the app would pass on for what somebody typed. */
public class Names { public static void main(String[] typed) {
    for (String t : typed) { java.util.Properties p = new java.util.Properties(); String n = PlayerName.clean(t); if (PlayerName.problem(n) == PlayerName.FINE) PlayerName.set(p, n); System.out.println(PlayerName.of(p)); }
} }
J
javac -d "$out" "$here/../../port/app/PlayerName.java" "$out/Names.java"
mapfile -t names < <(java -cp "$out" dev.ctrnf.testapp.Names "Rocky" "  Ann  " "x_X-99" "Player Two" "ABCDEFGHIJKLMNOP" "ABCDEFGHIJKLMNOPQ" "لاعب" "" "Player")
[ "$(printf '%s|' "${names[@]}")" = "Rocky|Ann|x_X-99|Player Two|ABCDEFGHIJKLMNOP|Player|Player|Player|Player|" ] || { printf 'FAIL names: %s\n' "${names[@]}"; exit 1; }
cd "$tree"
ATRAC9_DIR="${2:-${ATRAC9_DIR:-}}" bash tests/core/build.sh "$out" > "$out/build.log" 2>&1 || { tail -20 "$out/build.log"; exit 1; }
cc -std=c11 -g -Wall -Wextra -Werror -pthread -DOCTR_CORE_ONLY=1 -DBB_NO_SDL=1 -I. -Isrc -c "$here/player_name_test.c" -o "$out/test.o"
cc "$out/test.o" $(ls "$out"/obj/*.o | grep -v '/probe.o$') "$out/libatrac9.a" -pthread -no-pie -rdynamic -lm -ldl -o "$out/test"
"$out/test" "${names[@]}"
