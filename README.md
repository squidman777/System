# System • interface preview

Private, offline Android 11+ app. There are four tabs. No Device Owner, DNS, VPN, accessibility service, notification permission or setup code is required. Progress is intentionally unavailable. No quests are assigned.

## Install safely

1. Read [signing and update instructions](SIGNING.md) before replacing a previous build. This preview may have a different key. If you need existing data, do not uninstall. Use a separate test device instead.
2. Sign into GitHub. In the PR's successful Android run, download **System-debug-preview** under Artifacts. Extract the ZIP and open **app-debug.apk** on your phone.
3. If prompted, temporarily allow that file manager to install apps. Install System and turn that permission back off. Leave Play Protect on.

## Check the interface

- Open System. Daily Quests shows five unassigned areas in one window. Begin Quest is disabled.
- Tap Status. Name, title, rank, level, XP, journey day and six attributes have no earned values. Press Back to return to Daily Quests.
- Tap History. Expect an empty timeline. Back returns to Daily Quests. Back again leaves the app.
- Open Settings. Enter a player name, choose brighter accents and reduce motion. Check that Status shows the name and tab fades stop. Future protections are plain text.
- Scroll down in Settings. Check “Local storage ready” and the first-open date. Fully close System and reopen it. Check the name, toggles and date again. Rotate the phone and try larger Android text. The screens should scroll without losing the selected tab.
- No notifications or simulated events are generated. The reusable notice window is reserved for real future events.

## Optional USB check

Install Android SDK Platform Tools on a computer. Enable developer options by tapping Build number seven times. Enable USB debugging, connect to your own computer and approve the prompt. Run from the extracted folder.

```sh
adb devices
adb install -r app-debug.apk
adb shell am start -W -n com.me.system/.MainActivity
adb shell input keyevent BACK
adb shell am force-stop com.me.system
adb shell am start -W -n com.me.system/.MainActivity
```

These list connected devices, install or update a compatible build, launch, press Back, fully stop and reopen. Turn USB debugging off afterward. Never use device-owner or reset commands here.

## Build

With JDK 21, Android SDK Platform 36 and Build Tools 35.0.0 run
`./gradlew testDebugUnitTest testReleaseUnitTest lint assembleDebug` from the project root (gradlew.bat on Windows). Find the APK in app/build/outputs/apk/debug/. JVM storage tests use a fake DAO. Run scripts/navigation.py with Python 3 only against a clean test emulator with the preview installed and adb on PATH. It changes emulator preferences and saves screenshots.
