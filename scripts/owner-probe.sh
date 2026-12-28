#!/usr/bin/env bash
# Only for the disposable AVD started inside this GitHub-hosted CI job.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]]
adb emu avd name | grep -q '^rc36'
component=com.me.system.probe/com.me.system.Admin
trap 'echo "::error::Owner probe failed at line $LINENO"' ERR
adb install -t app/build/outputs/apk/trial/app-trial.apk
adb install -t app/build/outputs/apk/development/app-development.apk
adb install -t app/build/outputs/apk/androidTest/development/*.apk
# Only this isolated, disposable test identity receives VPN consent on the test AVD.
adb shell appops set com.me.system.probe ACTIVATE_VPN allow
adb shell pm grant com.me.system.probe android.permission.POST_NOTIFICATIONS
standard=$(adb shell am instrument -w -e standard true com.me.system.probe.test/com.me.system.OwnerProbe)
printf '%s\n' "$standard"
if ! grep -q 'ownerResult=PASS' <<< "$standard"; then
  echo "::error::$(grep 'vpnResult=' <<< "$standard" || true)"
  echo "::error::Standard probe $(grep -E 'failure=|shortMsg=|Error=' <<< "$standard" |head -1)"
  exit 1
fi
echo "::notice::$(grep 'vpnResult=' <<< "$standard")"
echo "::notice::$(grep 'tamperResult=' <<< "$standard")"
adb shell pm clear com.me.system.probe | grep -q Success
adb shell appops set com.me.system.probe ACTIVATE_VPN default
adb shell dpm set-device-owner --user 0 "$component"
trap 'adb shell dpm remove-active-admin --user 0 "$component"' EXIT
output=$(adb shell am instrument -w com.me.system.probe.test/com.me.system.OwnerProbe)
printf '%s\n' "$output"
if ! grep -q 'ownerResult=PASS' <<< "$output"; then
  echo "::error::$(grep -E 'failure=|shortMsg=|Error=' <<< "$output" |head -1)"
  exit 1
fi
dns=$(grep 'dnsResult=' <<< "$output")
echo "::notice::$dns"
echo "Android 16 owner probe passed. $dns" >> "$GITHUB_STEP_SUMMARY"
adb shell dpm remove-active-admin --user 0 "$component"
trap - EXIT
