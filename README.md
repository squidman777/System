# System · RC3

For protected DNS, permanent signing and authorized Device Owner setup read [RC3.md](RC3.md) first. Never provision Trial or a temporary CI APK.
## Keep your RC1 data

**Leave RC1 installed.** If you downloaded RC1 from a pull request, the runner used a temporary signing key. Its matching private key is unavailable here. Android requires it for an in-place update. No APK can read another installation's private Room database. Clearing storage, uninstalling or resetting the phone can permanently erase data.

1. Download **System-RC3-side-by-side** from GitHub Actions, extract the ZIP, and open **app-trial.apk**. The app is named **System Trial**. Allow installation from Files only temporarily and leave Play Protect on.
2. Trial has independent, initially empty storage. It cannot administer your device. Use it to check the interface and see the current network's Private DNS status. No reset is needed.
3. For your normal long-term installation, follow [signing](SIGNING.md). **System-RC** retains com.me.system. Use it to update only when the certificate matches. Its database migration preserves existing rows, first-open date, identity and preferences. A new CI key cannot replace a prior CI installation.

## Check the fixes

- Open Daily Quests. Inspect day, XP, actual exercise targets, study topic and challenges. Accept Quest starts the first unfinished task. Tap any objective to work on it. Back returns to the list.
- Follow the technique cues and log what you actually completed. Use a stable support. Leave two reps in reserve. Stop if you feel pain. Use the rest option or Settings → Training and study → Health. A safer setting takes effect immediately. Harder training resumes no earlier than tomorrow. No penalty workout.
- Complete a strength session and rate effort. Compare Status and History before and after relaunch. One objective earns 10 XP once. Positive strength work earns one STR habit count. Walking or rest earns no STR. All six earn another 20 XP. No promises of ability or health outcomes.
- Check illness mode. Excused tasks carry no target or new XP. RC1 rest confirmations retain historical XP. Older ambiguous records without evidence cannot be treated as completed strength work. Previously saved session totals and new individual sets are separate.
- Set school preference, current weak or unfinished subject, chapter and exam date once. Study uses your own Plus Two text and verified past questions when available. Use the timer and record actual study minutes. No questions are represented as official exam material.
- Sleep earns VIT separately from daytime eligibility. Game access requires a managed phone, an explicit selection, and one continuous shared window. Reductions below the approved adaptive schedule or a modified workout require trusted approval for access, never for resting.
- Open Settings → Protection center. Refresh after changing networks. See [protection and recovery](ACCEPTANCE.md). Notifications are dismissible in-app notices. Self-reported activity is not independently measured.

## Optional USB test

With Android Platform Tools, a trusted computer and authorized USB debugging, run these from the extracted Trial folder. They list devices, install the trial, open it and fully stop it. Reopen it normally to verify persistence. Disable USB debugging afterward.

```sh
adb devices
adb install app-trial.apk
adb shell am start -W -n com.me.system.trial/com.me.system.MainActivity
adb shell am force-stop com.me.system.trial
```

## Build

JDK 21, Android SDK 36, Build Tools 35.0.0. Run `./gradlew test lint lintCandidate lintRelease lintDevelopment lintTrial assembleDebug assembleCandidate assembleTrial assembleDevelopment assembleRelease`, then `python3 scripts/check_migration.py`. APKs are under app/build/outputs/apk. The navigation script is for a clean emulator only.
