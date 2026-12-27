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

## Release candidate
System-RC is non-debuggable but uses a temporary test certificate in CI and the local Android test certificate when built here. It deliberately cannot control a device. The protected workflow above signs only the stable debug channel. For private managed-device trials have the owner generate and securely back up a separate personal signing identity in Android Studio (Build → Generate Signed Bundle / APK → APK). Choose development for a supervised testOnly trial. Use release only after validation. Never put a key or its password in this checkout, a workflow log or a message. The development and release Gradle outputs are intentionally unsigned. Match installed package name, certificate and nondecreasing version code on every update.
