#!/usr/bin/env bash
# External monitor for a test run on the phone, from the PC over adb (no root, nothing changed on the phone).
#   tests/perf/adb-monitor.sh OUT_DIR SECONDS [INTERVAL_S] [SHOT_EVERY_S]
# ADB (default: adb) and APP (default: dev.ctrnf.testapp) from the environment.
# First every source is tried once; probe.txt says which work. Then every INTERVAL_S (default 2):
#   device.csv  host and device wall time, thermal status, battery temperature and current, the thermal HAL's
#               typed readings (hal_cpu_max_c / hal_gpu_max_c: maxima over the sensors the HAL itself gives
#               type CPU (0) / GPU (1); hal_skin_c: type SKIN (3)), CPU frequencies
#               (sysfs as the shell user), GPU KGSL files the shell can read, the game process's RSS and CPU ticks
#   dumps/      raw dumpsys thermalservice / battery / meminfo / cpuinfo / gfxinfo every 30 s, with time in the name
#   screens/    adb screencap every SHOT_EVERY_S (default 20; 0 = none), file name = device wall time in ms;
#               and one for each new line of the newest app session's screenshots/requests.txt (the app asks
#               there on a scene change, FPS drop or device loss, since it cannot capture the game's layer itself):
#               <device ms>-req-<reason>.png, at most INTERVAL_S after the request
# Times: device_ms is the phone's wall clock (date +%s%3N); the app's session_info.json has its start in the
# same clock, so both can be lined up. Nothing here needs or uses root.
set -uo pipefail
out=$1; secs=$2; every=${3:-2}; shot_every=${4:-20}
ADB=${ADB:-adb}; APP=${APP:-dev.ctrnf.testapp}
mkdir -p "$out/dumps" "$out/screens"
sh() { "$ADB" shell "$@" </dev/null 2>/dev/null | tr -d '\r'; }

# ---- probe
probe=$out/probe.txt
: > "$probe"
try() { # name, command
    local r; r=$(sh "$2" | head -c 400)
    if [ -n "$r" ] && ! grep -qi "permission denied\|not found\|can't find\|unknown\|No such file\|Can't find service" <<<"$r"; then
        echo "OK   $1: $2" >> "$probe"; return 0
    fi
    echo "NO   $1: $2 -> $(head -1 <<<"$r")" >> "$probe"; return 1
}
try thermalservice "dumpsys thermalservice"
try battery "dumpsys battery"
try meminfo "dumpsys meminfo $APP"
try cpuinfo "dumpsys cpuinfo"
try gfxinfo "dumpsys gfxinfo $APP framestats"
try surfaceflinger "dumpsys SurfaceFlinger --latency"
try cpufreq "cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq"
try proc_stat "cat /proc/stat"
for f in gpubusy gpu_busy_percentage gpuclk devfreq/cur_freq clock_mhz temp; do try "kgsl_$f" "cat /sys/class/kgsl/kgsl-3d0/$f"; done
try thermal_zone0 "cat /sys/class/thermal/thermal_zone0/temp"
try power_hal "dumpsys power | grep -i -m3 thermal"
# The HAL's own throttling thresholds (light, moderate, severe, critical, emergency, shutdown order as in the dump).
sh "dumpsys thermalservice" | grep "TemperatureThreshold{mType=[0-3]," >> "$probe"
cat "$probe"

ncpu=$(sh "ls -d /sys/devices/system/cpu/cpu[0-9]*" | wc -l)
kgsl=()
for f in gpubusy gpuclk devfreq/cur_freq gpu_busy_percentage; do grep -q "^OK   kgsl_$f" "$probe" && kgsl+=("$f"); done
hdr="host_ms,device_ms,thermal_status,battery_c,battery_ua,hal_cpu_max_c,hal_gpu_max_c,hal_skin_c"
for ((i = 0; i < ncpu; ++i)); do hdr+=",cpu${i}_khz"; done
for f in "${kgsl[@]}"; do hdr+=",kgsl_${f//\//_}"; done
hdr+=",game_pid,game_rss_kb,game_ticks"
echo "$hdr" > "$out/device.csv"

# One adb shell call per sample, so the values are close together in time.
script='echo D=$(date +%s%3N);'
script+='th=$(dumpsys thermalservice); echo T=$(echo "$th" | grep -m1 "Thermal Status" | grep -o "[0-9]*$");'
script+='echo H=$(echo "$th" | sed -n "/Current temperatures from HAL/,/Current cooling/p" | awk -F"[=,]" "\$4==0{if(c==\"\"||\$2>c)c=\$2} \$4==1{if(g==\"\"||\$2>g)g=\$2} \$4==3{k=\$2} END{print c\",\"g\",\"k}");'
script+='echo B=$(dumpsys battery | grep -m1 " temperature:" | grep -o "[0-9]*$");'
script+='echo C=$(cat /sys/class/power_supply/battery/current_now 2>/dev/null);'
script+='for c in /sys/devices/system/cpu/cpu[0-9]*; do echo F=$(cat $c/cpufreq/scaling_cur_freq 2>/dev/null); done;'
for f in "${kgsl[@]}"; do script+="echo K=\$(cat /sys/class/kgsl/kgsl-3d0/$f 2>/dev/null | tr ' ' '/');"; done
script+='p=$(pidof liboctr.so); echo P=$p;'
script+="q=\$(ls -d /sdcard/Android/data/$APP/files/perf/*/ 2>/dev/null | tail -1); r=\${q}screenshots/requests.txt;"
script+='echo Q=$(cat $r 2>/dev/null | wc -l); echo L=$(tail -1 $r 2>/dev/null | cut -d, -f2 | tr -c "A-Za-z0-9\n-" _);'
script+='[ -n "$p" ] && echo R=$(grep VmRSS /proc/$p/status 2>/dev/null | grep -o "[0-9]*") && echo S=$(cut -d" " -f14,15 /proc/$p/stat 2>/dev/null | tr " " "+");'

start=$(date +%s)
last_dump=0; last_shot=0; last_req=
while (( $(date +%s) - start < secs )); do
    t0=$(date +%s%3N)
    vals=$(sh "$script")
    get() { grep "^$1=" <<<"$vals" | cut -d= -f2- | head -1; }
    row="$t0,$(get D),$(get T),$(get B),$(get C),$(get H)"
    mapfile -t fr < <(grep "^F=" <<<"$vals" | cut -d= -f2)
    for ((i = 0; i < ncpu; ++i)); do row+=",${fr[$i]:-}"; done
    mapfile -t kg < <(grep "^K=" <<<"$vals" | cut -d= -f2)
    for ((i = 0; i < ${#kgsl[@]}; ++i)); do row+=",${kg[$i]:-}"; done
    ticks=$(get S); [ -n "$ticks" ] && ticks=$((ticks))
    row+=",$(get P),$(get R),$ticks"
    echo "$row" >> "$out/device.csv"
    now=$(date +%s)
    if (( now - last_dump >= 30 )); then
        last_dump=$now; d=$(get D)
        sh "dumpsys thermalservice" > "$out/dumps/$d-thermalservice.txt"
        sh "dumpsys battery" > "$out/dumps/$d-battery.txt"
        sh "dumpsys meminfo $APP" > "$out/dumps/$d-meminfo.txt"
        sh "dumpsys cpuinfo" > "$out/dumps/$d-cpuinfo.txt"
        grep -q "^OK   gfxinfo" "$probe" && sh "dumpsys gfxinfo $APP" > "$out/dumps/$d-gfxinfo.txt"
    fi
    if (( shot_every > 0 && now - last_shot >= shot_every )); then
        last_shot=$now
        "$ADB" exec-out screencap -p </dev/null > "$out/screens/$(get D).png" 2>/dev/null
    fi
    req=$(get Q)
    if [ -n "$req" ] && [ -n "$last_req" ] && (( req > last_req )); then
        "$ADB" exec-out screencap -p </dev/null > "$out/screens/$(get D)-req-$(get L).png" 2>/dev/null
    fi
    [ -n "$req" ] && last_req=$req
    sleep "$every"
done
echo "adb monitor done: $out ($(($(wc -l < "$out/device.csv") - 1)) samples)"
