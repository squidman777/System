#!/usr/bin/env bash
# Fresh GitHub-hosted Linux runner only. Report emulator failures even when logs are inaccessible.
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$RUNNER_TEMP/avds"
mkdir -p "$ANDROID_AVD_HOME"
sudo chown "$USER" /dev/kvm
image='system-images;android-36;default;x86_64'
sdkmanager "emulator" "platform-tools" "$image"
emulator -accel-check
echo no | avdmanager create avd -n rc36 -k "$image" -d pixel_6
if [[ -f "$ANDROID_AVD_HOME/rc36.avd/config.ini" ]]; then
    sed -i -E 's/^hw.lcd.width *=.*/hw.lcd.width=720/;s/^hw.lcd.height *=.*/hw.lcd.height=1600/;s/^hw.lcd.density *=.*/hw.lcd.density=280/' "$(find "$ANDROID_AVD_HOME" -name config.ini -print -quit)"
fi
log="$RUNNER_TEMP/boot.log"
adb start-server
emulator -avd rc36 -no-window -noaudio -no-boot-anim -no-snapshot -gpu software \
    -feature -Vulkan -camera-back none -camera-front none -cores 2 -memory 3072 -verbose >"$log" 2>&1 &
pid=$!
trap 'adb emu kill || true' EXIT
for i in {1..100}; do
    if ! kill -0 "$pid" 2>/dev/null; then break; fi
    if timeout 6 adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1; then
        adb shell getprop ro.build.version.sdk | grep -q '^36'
        bash scripts/emulator.sh
        exit 0
    fi
    sleep 3
done
echo "::error::Android 16 boot failed"
grep -Ei 'panic|error|failed|fatal|disk space|kvm' "$log" | tail -12 | cut -c1-200 | sed 's/^/::error::/' || true
tail -6 "$log" | cut -c1-160 | sed 's/^/::error::/'
exit 1
