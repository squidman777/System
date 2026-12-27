# System 0.9.0 RC1

Personal offline Android 11+ app targeting Android 16. Use **System-RC** for the player trial. Owner controls are unavailable in this candidate.

## Install and try

1. Download the APK from the task or sign into GitHub, open the candidate's Android run, download System-RC under Artifacts and extract app-candidate.apk. Choose one source and stick with it. CI and local keys differ. If Android refuses an update, stop. Uninstalling erases progress. Read [signing](SIGNING.md).
2. Open the APK in Files. If prompted, temporarily allow that file manager to install apps, then turn it off again. Keep Play Protect enabled. No device management, special permission or reset is needed.
3. Open System. Tap Begin Quest, or tap any open objective. Back returns to the list. Record honest effort, including incomplete sets. Study sessions use self-reported minutes. Meditation has a five-minute timer and accepts practice already done. Evening reflection is optional.
4. In Settings set a name, adjust motion, and scroll to training and study. Tap each selector to cycle choices. School defaults on. Enter an exam date as YYYY-MM-DD and select its subject. New preferences apply tomorrow. A more protective health mode applies today. Switch back when well for the next assignment.
5. Check Status and History. Each unique objective gives 10 XP, all six add 20 extra. Every 120 XP gives a level, every 1,200 advances rank up to S. There is no loss for missing days. Rest confirmations count toward consistency. Attributes count logged habits, not ability. Dates follow the phone. Open the app for daily assignments, milestone messages and weekly reviews. No background notification permission is needed.
6. Confirm a completed objective stays done after closing and reopening. Change tabs, press Back, try landscape and larger text. Check the first-open date under Settings. Try code setup only with your trusted person present. Setup is optional for player use.

## Limits and safety

The journey starts with the first assigned day and spans 90 calendar days. New assignments stop afterward. Self-reports, clock changes and missed openings can affect results. The weekly rule requires three controlled sessions with good recovery and two reps left. It adds a rep or advances the push-up angle while resetting volume. Scaling follows progressive resistance principles, not a medical assessment. Height, weight and prior maximum are editable context only. Use stable surfaces, stop with pain, and obtain appropriate guidance for illness or injury. No promised outcomes. Academic missions use your current textbook and entered chapter, with spaced reviews. No past paper or official syllabus is bundled.

See [release and recovery checklist](ACCEPTANCE.md) before considering managed-device testing.

## Optional computer checks

Install Android Platform Tools and turn on USB debugging only for a trusted computer. Unlock the phone and approve the connection. From the folder containing the APK:

```sh
adb devices
adb install -r app-candidate.apk
adb shell am start -W -n com.me.system/.MainActivity
adb shell am force-stop com.me.system
adb shell am start -W -n com.me.system/.MainActivity
```

These list devices, install or update with a matching signature, launch, fully close and reopen. Turn USB debugging back off.

Build with JDK 21, SDK 36 and Build Tools 35.0.0. Run `./gradlew test lint assembleDebug assembleCandidate assembleRelease assembleDevelopment` then `python3 scripts/check_migration.py`. Use gradlew.bat on Windows. APKs go under app/build/outputs/apk. scripts/emulator.sh is exclusively for a clean test emulator, as it changes display settings and records sample progress.
