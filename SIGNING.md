# Keeping the same test identity

PR builds produce **System-debug-preview** with temporary keys. Use a spare device or emulator. Phase 1 CI keys were temporary too. Android refuses an update signed by another key. Uninstalling clears local data, including the first-open date. Stop if you need to keep it. The same application ID is used throughout.

For repeat installs use **System-debug-stable** only. This is a debuggable test app. Never use a production key. The signing job runs on a fresh runner without checking out code, only after validation on a manually started main run. Missing credentials or a mismatched fingerprint fail signing. Never paste secrets in chat or commit them.

1. On your own computer with JDK 21 and GitHub CLI installed, sign in with `gh auth login`. In GitHub open the repository → Settings → Environments → New environment. Name it **debug-signing**. Restrict deployment to the **main branch** only. Protect main and review workflow changes before merging. Require a reviewer if available.
2. In Bash (macOS, Linux or Git Bash) outside the checkout, run once. Choose a long unique password when prompted and keep it and an encrypted backup of the file in a safe place. Do not generate a new key for later builds.

```bash
umask 077
keytool -genkeypair -storetype PKCS12 -keystore system-debug.p12 -alias systemdebug -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=System Debug"
```

3. From that folder run each line. Enter the same password at the hidden prompts. These commands send two environment secrets and a public fingerprint directly to GitHub. Check each succeeds.

```bash
repo=squidman777/System
base64 < system-debug.p12 | tr -d '\r\n' | gh secret set SYSTEM_DEBUG_P12 -R "$repo" --env debug-signing
gh secret set SYSTEM_DEBUG_PASSWORD -R "$repo" --env debug-signing
keytool -exportcert -alias systemdebug -keystore system-debug.p12 -file system-debug.cer
openssl dgst -sha256 system-debug.cer | awk '{print $NF}' | gh variable set SYSTEM_DEBUG_SHA256 -R "$repo" --env debug-signing
```

4. Once merged, choose Actions → Android → Run workflow → main. Download **System-debug-stable** after success. Repeat on the next update. Check both summaries show the same fingerprint and install with `adb install -r System-debug.apk`. Verify the saved name and date survive. No stable artifact is produced for PRs.

## RC3 · permanent private signing

For the tested offline signing kit and enrollment instructions use [RC3.md](RC3.md). The Android Studio method below remains available. For an existing personal key reuse the original alias.

Use Android Studio on a computer you trust. Download the project and open its folder. Choose Build → Generate Signed Bundle / APK → APK → Create new. Store the keystore outside the repository. Choose a unique alias, a strong password, a long validity period and make two secure offline backups. Keep the alias and password in your password manager. Do not use the debug key for managed builds.

Select **development** for the supervised testOnly drill and name the resulting signed file system-development.apk. Use **release** for a permanent installation only after the acceptance checklist. Reuse the same keystore and alias for every update. These local builds do not need GitHub Secrets. The CI stable-debug job above is only for debug testing. Trial uses com.me.system.trial and does not share storage with com.me.system.

With Platform Tools and Android Build Tools on your computer, find the installed base APK using `adb shell pm path com.me.system`. Copy the base path after package: into `adb pull "PATH" installed.apk`. Use `apksigner verify --print-certs installed.apk` and the same command on the proposed new APK. Compare the signer SHA-256 lines. With matching certificates and package name and a nondecreasing version, use `adb install -r new.apk`. If they differ, stop. Do not uninstall to work around it. A certificate fingerprint is public and cannot recreate the private key. The previous temporary CI signing key was not retained.
