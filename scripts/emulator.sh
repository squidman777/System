#!/usr/bin/env bash
set -euo pipefail
trap 'adb logcat -d -b crash -t 15 | sed "s/^/::error::/"' ERR
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell wm size 720x1600
adb shell wm density 280
sleep 45
adb shell input keyevent 82
adb install app/build/outputs/apk/candidate/app-candidate.apk
python3 scripts/navigation.py
bash scripts/owner-probe.sh
