#!/usr/bin/env bash
# The GPU probe (port/app/probe/gpuprobe.c) on this computer against stand-in drivers (fake_driver.c). Needs clang or gcc and the
# Vulkan headers (VULKAN_INCLUDE; default: the NDK's). Usage: tests/probe/run.sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
inc=${VULKAN_INCLUDE:-${ANDROID_SDK:-$HOME/Android/Sdk}/ndk/29.0.14206865/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/include}
cc=${CC:-$(command -v clang || command -v gcc)}
o=$(mktemp -d); trap 'rm -rf "$o"' EXIT
mkdir "$o/inc"; ln -s "$inc/vulkan" "$o/inc/vulkan"; ln -s "$inc/vk_video" "$o/inc/vk_video" # these two only: the rest are Android's own headers
"$cc" -std=gnu11 -Wall -Wextra -Werror -g -fsanitize=undefined -I"$o/inc" "$here/../../port/app/probe/gpuprobe.c" -ldl -o "$o/probe"
passed=0; failed=0
t() { # name, define, what the output must hold (one per line)...
    local name=$1 def=$2; shift 2
    "$cc" -std=gnu11 -Wall -Wextra -shared -fPIC -I"$o/inc" $def "$here/fake_driver.c" -o "$o/$name.so"
    "$o/probe" "$o/$name.so" > "$o/$name.txt" 2>&1 || true
    for want; do
        if grep -qxF -- "$want" "$o/$name.txt"; then passed=$((passed + 1)); else failed=$((failed + 1)); echo "FAIL $name: no line '$want' in:"; sed 's/^/    /' "$o/$name.txt"; fi
    done
}
t icd "" "entry=vk_icdGetInstanceProcAddr" "device=Turnip Adreno (TM) 750 ok=1" "vendor=0x5143" "id=0x43051401" "api=1.4.363" "version=26.3.2" "missing=" "driver=turnip Mesa driver" "info=Mesa 26.3.2" "ok=1"
t hal -DHAL "entry=HMI" "device=Turnip Adreno (TM) 750 ok=1" "missing=" "ok=1"
t nogpu -DNO_GPU "error=devices: 0"
t old -DOLD "api=1.1.128" "ok=1"
t poor -DPOOR "missing=VK_KHR_push_descriptor,robustness2 features" "ok=1"
t crash -DCRASH "probe=1"
if grep -q '^ok=' "$o/crash.txt"; then failed=$((failed + 1)); echo "FAIL a crashed driver counts as good"; else passed=$((passed + 1)); fi
echo 'int x;' > "$o/n.c"; "$cc" -shared -fPIC "$o/n.c" -o "$o/none.so"
"$o/probe" "$o/none.so" | grep -qx "error=entry: none" && passed=$((passed + 1)) || { failed=$((failed + 1)); echo "FAIL a library that is no driver"; }
"$o/probe" "$o/missing.so" | grep -q "^error=load: " && passed=$((passed + 1)) || { failed=$((failed + 1)); echo "FAIL a file that is not there"; }
echo "probe: $passed passed, $failed failed"
[ "$failed" = 0 ]
