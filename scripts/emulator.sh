#!/usr/bin/env bash
set -euo pipefail
trap 'adb logcat -d -b crash -t 15 | sed "s/^/::error::/"' ERR
adb shell wm size 1080x2400
adb shell wm density 400
adb shell input keyevent 82
adb install app/build/outputs/apk/candidate/app-candidate.apk
python3 scripts/navigation.py
