# System RC3 · Android 16 owner setup

## Before you touch the phone

Installing an APK or enabling the ordinary device administrator switch cannot grant Device Owner. In RC2 Trial the admin receiver was absent. Debug builds refuse ownership operations. The standard RC2 candidate checked actual ownership, required Automatic DNS, and lacked the internet permission needed for Android's DNS-over-TLS preflight. Its strict switch was deliberately gated. RC3 accepts Automatic or an existing CleanBrowsing hostname and requests internet permission for Android's resolver check. No cloud account or traffic interception is involved.

**Keep RC1 and RC2 installed if you need their data.** System uses com.me.system. Trial has its own isolated storage. Android requires the same signing identity for an update. The previous temporary GitHub keys are not available, and the app excludes its data from backups. An unsigned kit, fresh signing key or device reset cannot recover those records. Do not uninstall, reset, or remove accounts to resolve this. For a matching prior personal key use that identity in Android Studio rather than generating a new key. RC3 does not change the Room schema.

Use the candidate APK only for unmanaged testing. It cannot enable strict mode. Do not enroll a CI-signed build. Use a **spare test phone** with no needed data, accounts, work profile or other management. Keep the trusted person present through recovery. Have an independent recovery plan with the manufacturer before enrollment.

## Sign on your own computer

1. Download **System-private-signing-kit** from the successful Android job and extract it. Install JDK 21, Python 3, and in Android Studio → SDK Manager → SDK Tools install Android SDK Platform-Tools and Android SDK Build-Tools 35.0.0. Add the JDK bin, platform-tools and build-tools/35.0.0 directories to PATH. Verify that keytool, adb and apksigner run in a terminal.
2. In the extracted folder, for a **new installation only**, run the following. On Windows use Python 3 via py if needed. The key directory must be private, outside Git, and kept across builds. The signing password is separate from the in-app authorization code.

    python3 scripts/sign_private.py app/build/outputs/apk/development/app-development-unsigned.apk ~/SystemSigning --first-install

3. Choose a long unique password when keytool prompts. Repeat that password at certificate export and signing prompts. Back up System.p12 and certificate.sha256 privately in two secure locations and save the password in a password manager. The tool verifies the signer before reporting success. Do not send any of these credentials to chat or GitHub.
4. For subsequent builds use the same directory and **omit --first-install**. Use the development file for supervised recovery drills. Only after full device acceptance, sign the release with the same directory:

    python3 scripts/sign_private.py app/build/outputs/apk/release/app-release-unsigned.apk ~/SystemSigning

5. Before any upgrade compare the digest from apksigner verify --print-certs on both APKs. Stop on a mismatch. See SIGNING.md for pulling the installed base APK. The signing kit produces app-development-signed.apk or app-release-signed.apk beside its unsigned input. Never install a production build over a managed test installation until the test owner has been legitimately removed.

## Realme Narzo 70 Turbo

Realme UI labels vary with firmware. Search Settings for Build number, usually under About device → Version. Tap it seven times. In Developer options enable USB debugging, connect to your own computer, unlock and approve only that computer. From the folder holding the signed APK run these **read-only** checks first.

    adb devices
    adb shell dpm list-owners
    adb shell pm list users
    adb shell pm path com.me.system

Stop if another owner, secondary users, valuable existing data or a conflicting signer is present. ADB provisioning may work without reset on an eligible clean device. A normal configured phone with accounts or profiles often fails Android's eligibility checks. Only the device can confirm eligibility. If refused, keep it intact. A fresh fully managed setup may require a separately authorized reset. No reset is included here.

Only with explicit informed consent on the clean test phone install the development APK. Open Settings → Trusted-person authorization inside System. Have your trusted person set and verify the code, try an incorrect entry and wait for the cooldown. No reset code exists. Then, if you have approved Device Owner provisioning, run the second group.

    adb install -t app-development-signed.apk

    adb shell dpm set-device-owner --user 0 com.me.system/.Admin
    adb shell dpm list-owners

The second group grants management rights. Stop on any error. Keep USB access available on the supervised test phone for removal. Normal production use should not leave USB debugging enabled.

## Activate and verify

1. Android Settings → Connection & sharing → Private DNS. Record the existing choice. Automatic or an existing CleanBrowsing hostname is supported. Do not overwrite a work-managed DNS or Chrome setup. Use a working connection that allows DNS-over-TLS on TCP 853.
2. System → Settings → Protection center → Refresh readback. Confirm **System is owner**. Choose Authorize, enter the trusted code and select Managed DNS. Confirm **family-filter-dns.cleanbrowsing.org**. The Adult endpoint is different. Select only optional nonessential Play apps. Explicit browser and social selections are independent of entertainment. Never select an essential contact or school tool. Confirm the displayed consent and choose Apply selected policies.
3. Refresh. Check the exact provider and DNS/VPN settings locks. Try to edit Private DNS in Android Settings. It should be disabled. Check Chrome's chrome://policy for ForceGoogleSafeSearch, ForceYouTubeRestrict and IncognitoModeAvailability. Check Google SafeSearch and youtube.com/check_content_restrictions. Use CleanBrowsing's official harmless resolver check. Test on mobile and Wi-Fi. Provider readback cannot prove content blocking. VPN settings restrictions don't disable every installed tunnel. Embedded resolvers, native apps and images are outside guaranteed coverage.
4. Check selected apps cannot launch before, during or after the game window. Verify phone, SMS, emergency dialer without calling, maps, school apps, banking/UPI, camera, authenticator and accessibility. Verify again after reboot and first unlock. RC3 rechecks owner state on startup and system events. If readback fails, connectivity breaks or any essential app is affected, use recovery immediately.
5. Test the wrong code against recovery. Confirm protections remain. With the correct code and your trusted person, use Protection center → Authorize → Run recovery drill after confirming real managed DNS or suspension. Verify DNS returns to Automatic, VPN and DNS controls work, apps reopen and Chrome policies clear. Only after verifying this on the physical device may the trusted person reapply selected policies and separately consent to strict mode. The drill expires on app or OS changes. Test the actual release build again. Strict mode requests app control, uninstall, safe boot, Settings reset and time restrictions. Hardware recovery remains available. No bypass-proof guarantee.

## Emergency recovery

Settings → Recovery → Authorize → enter the trusted code → Emergency unlock. Verify every restriction and suspension is removed. Retry on incomplete readback. This leaves ownership in place. For a testOnly development installation only, after successful recovery and with explicit approval, use

    adb shell dpm remove-active-admin --user 0 com.me.system/.Admin
    adb shell dpm list-owners

Manufacturer policy can still reject removal. Production owners cannot rely on that command. Use authorized management deprovisioning or Realme support. Removal may require a separately authorized reset. Losing the code or installing an incompatible update can make recovery difficult. Never enroll without a tested exit plan.

## Scope and diagnostics

The Android 16 framework's [DevicePolicyManager](https://developer.android.com/reference/android/app/admin/DevicePolicyManager) validates the resolver on a worker thread. Unaffiliated secondary users or profiles can prevent DNS policy application. Check Protection center after network changes. A mismatched hostname, missing restrictions, owner loss, interrupted recovery or unexpected app state requires attention. Restart the app for a policy recheck. Do not assume real-time monitoring or availability before first unlock.

The trusted person approves only eligible non-system Play installs from the existing catalog. The app remembers selected identities across restarts and checks the signer before restoring a suspension. After an RC2 update or a signer change, review the list and explicitly reauthorize if needed. Unrecognized apps, default handlers and uncertain essentials are excluded. No method can infer which social app is essential to you. Keep those apps unselected. Never treat a successful suspension request as proof that all routes to content are blocked.

The in-app code is separate from the signing password. A random 32-byte salt and 600,000-round PBKDF2-HMAC-SHA256 derivation are kept in private backup-excluded storage. Failed attempts back off up to 15 minutes. The app uses elapsed time on the same boot and a bounded wall-clock deadline after reboot. No plaintext code or recovery override is stored. This does not defend a compromised OS.
