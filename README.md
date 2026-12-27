# System

Phase 1 is a private Android 11–16 test shell. It saves only the first-open calendar date in a local Room database. This is not the start of the 90-day journey. No accounts, setup code, admin activation or network connection are needed.

## Try it on the phone

1. Sign in to GitHub. Open the successful Android run for the PR and download **System-debug** under Artifacts. Extract the ZIP and find **app-debug.apk**.
2. Tap the APK in Files. If prompted, temporarily allow this file manager to install unknown apps. Install, then turn that permission off again. Leave Play Protect on.
3. Open System. Expect a black screen with System, “Local storage ready” and today's date. If “Storage unavailable” appears or loading never finishes, the check failed.
4. Close the app, open it again, then repeat after a reboot or on another day. The original date should stay. No admin, DNS, VPN or accessibility prompts should appear. Report the phone model, Android version and exact error if a check fails.
5. Remove it through normal Android app settings when finished. Uninstalling deletes its local data.

## Optional USB check

Install Android SDK Platform Tools on a computer. Enable developer options by tapping the phone's build number seven times, then turn on USB debugging. Connect your own computer, unlock the phone and approve its USB prompt. In the folder containing the extracted APK run these one at a time.

```sh
adb devices
adb install -r app-debug.apk
adb shell am start -W -n com.me.system/.MainActivity
adb shell am force-stop com.me.system
adb shell am start -W -n com.me.system/.MainActivity
```

The first command should show “device”. The next installs or updates a matching build. The last three open, fully stop and reopen System. Check the date on screen. Turn USB debugging off afterward. Never run device-owner or reset commands for this phase.

## Building and updates

Use Android Studio with JDK 21, Android SDK Platform 36 and Build Tools 35.0.0. From the project root run:

```sh
./gradlew testDebugUnitTest testReleaseUnitTest lint assembleDebug
```

On Windows use gradlew.bat. The APK is in app/build/outputs/apk/debug/. Unit tests use a fake DAO. They cannot verify Android database I/O. Run the phone check above too.

Keep the same private signing key and package for updates. Local debug builds reuse the computer's debug keystore. CI runners can generate different debug keys, so consider CI APKs disposable. If Android reports a signature conflict, stop and use a build signed by the original key to preserve data. Never commit keys or passwords. Before long-term use, establish a separately backed-up private release key and increase versionCode on updates.
