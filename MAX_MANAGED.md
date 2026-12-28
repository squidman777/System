# System MAX · managed Android 16

**Start here.** This guide supersedes RC3 and RC4 setup. No enrollment, reset or strict activation is automatic. The Android owner role is powerful. Do not enroll your daily phone until you have a tested exit plan and a compatible update key.

## 1 · Preserve your data first

Use the **System-MAX-managed-signing-kit** from the successful workflow. Extract it on your private computer. The kit contains unsigned development and release APKs, a local signing tool and guides. Never enroll a trial, debug or temporary Actions-signed candidate.

Install JDK 21 and Python 3. In Android Studio's SDK Manager install Android SDK Platform-Tools and Build-Tools 35.0.0. Add their folders and the JDK bin directory to PATH. On Realme search Settings for Build number (often About device → Version), tap seven times, enable USB debugging under Developer options, then connect and approve just your own computer. Run these inspection commands in a terminal.

    adb devices
    adb shell dpm list-owners
    adb shell pm list users
    adb shell pm path com.me.system

Check Settings for accounts and a work profile. Stop on another owner, multiple users, accounts, valuable unbacked data or uncertainty about removal. A configured Android 16 phone may refuse enrollment. Only the phone can determine eligibility. A clean fully managed setup can require a factory reset. No reset or account removal is authorized by this guide.

If a package path appears, copy the base.apk path without the package prefix.

    adb pull PHONE_PATH_TO_BASE_APK installed.apk
    apksigner verify --print-certs installed.apk

Save the SHA-256 certificate fingerprint. **Existing RC4 progress stays in the installed app.** A new signing key cannot update another key's APK. If you used a temporary CI build and lost the key, stop here on that device. Do not uninstall or clear storage. There is no cross-key player import. Test on a separate eligible device. The trial has separate data.

**Mobile-only** — this build has no supported in-place phone-only enrollment. A device-admin switch grants fewer rights. Android enterprise QR provisioning requires setup-time enrollment with compatible DPC provisioning handlers and distribution infrastructure. This kit does not implement that flow. Wireless debugging is not a supported self-enrollment path here.

## 2 · Sign privately

For a new identity on a clean test device only, from the extracted directory run

    python3 scripts/sign_private.py app/build/outputs/apk/development/app-development-unsigned.apk ~/SystemSigning --first-install

Use a strong unique password at the prompts. Back up the entire SystemSigning directory and its password separately offline. Never send them to anyone. On Windows use py instead of python3 and a private full path instead of ~/SystemSigning. If you already have this signing directory omit --first-install. For a pre-existing identity made with other tools use your original signing process. Do not generate a replacement.

For the permanent release use the same identity

    python3 scripts/sign_private.py app/build/outputs/apk/release/app-release-unsigned.apk ~/SystemSigning
    apksigner verify --print-certs app/build/outputs/apk/release/app-release-signed.apk

Verify the fingerprint against the private record and any installed build. Only for a compatible upgrade use adb install -r with the signed release path. Never downgrade or uninstall to resolve an error. Verify history before enrollment. Development and release share an app ID. Keep the removable development rehearsal separate from production. Upgrading an enrolled testOnly owner does not establish a fresh production owner.

## 3 · Rehearse enrollment and removal

On a clean spare phone, with explicit consent and a working USB connection, install the personally signed testOnly package.

    adb install -t app/build/outputs/apk/development/app-development-signed.apk

Open System → Settings → Trusted-person authorization. Let the administrator set a unique passphrase, keep it privately offline and verify it. No master password exists. Confirm wrong entries incur a delay. Start with Private DNS on Automatic, unmanaged Chrome and no competing VPN. After reviewing recovery below, only if you explicitly accept Device Owner management, run

    adb shell dpm set-device-owner --user 0 com.me.system/.Admin
    adb shell dpm list-owners

Verify com.me.system is owner. Stop on refusal. Do not bypass enrollment checks. Rehearse the steps below without strict, recover and test removal. On a separately eligible production phone install app-release-signed.apk instead, without -t, configure the code and repeat the eligibility and enrollment steps. Test the actual release offline again. Disable USB and wireless debugging and revoke unneeded computer authorizations after supervised testing.

## 4 · Apply managed protection

1. Open Settings → Protection center → Configure protection → Managed. Confirm Android reports System is owner. Keep CleanBrowsing Family. Managed applies provider-hostname Private DNS and blocks native VPN and Private DNS configuration changes. Recovery restores Automatic.
2. Select Authorize always-on DNS VPN without lockdown. The owner grants the VPN through Android policy at Apply Managed. Locking VPN settings revokes ordinary VPN grants and can disconnect other VPN clients. Do not enable Block connections without VPN. This split tunnel carries system resolver traffic only. Lockdown could disable normal internet and essential services. If the OEM rejects the combination, recover and test managed Private DNS separately. Do not mark always-on verified.
3. Choose only optional apps. Tap to cycle permitted, always blocked or daily. Never select an essential communications, school or financial tool. Unknown apps and default browsers are excluded. Check selections after installs, role or signer changes. Daily apps require Usage access, Accessibility and Alarms & reminders. Allow notifications and Realme background startup. Confirm the displayed schedule and choices and authorize Apply Managed.
4. Check Android policy details. Compare the actual Settings controls with the checklist below. In Chrome inspect chrome://policy for ForceGoogleSafeSearch, ForceYouTubeRestrict, IncognitoModeAvailability and DnsOverHttpsMode. A DPM bundle alone cannot prove browser enforcement. Native YouTube and embedded browsers are separate.
5. Verify a blocked launch and network access. Disable mobile data, Wi-Fi and tethered Ethernet. In wizard step 6 run the offline recovery drill with the trusted person. Check every item below. Reconnect, reapply exactly the same provider, VPN and apps. Repeat the drill if the app version, firmware, signing identity or profile changed.
6. Only on the personally signed release, after confirming recovery, connectivity and essential access, choose strict mode with separate consent and authorization. This requests System uninstall and app-control protection, including force-stop/data clearing, and global Settings restrictions on app control, safe boot, reset and time changes. These affect ordinary device management. If any check fails, recover immediately. Strict configuration changes require recovery first.

## Offline emergency recovery

Keep this section available outside the phone. Open System → Settings → Recovery → Authorized recovery. Enter the trusted code. No internet is required. Check that suspension clears, the VPN stops, always-on is removed, Private DNS returns to Automatic, Chrome policies clear and the Settings restrictions lift. Refresh readback and retry if incomplete. Revoke unused Android permissions separately. The owner role remains and may itself prevent uninstall. If the code is lost or System cannot open, use the authorized owner removal plan. Do not count on a password reset.

Only for the enrolled **testOnly** build after recovery and with explicit approval

    adb shell dpm remove-active-admin --user 0 com.me.system/.Admin
    adb shell dpm list-owners

Production Device Owner removal is not guaranteed by ADB. Ask the authorized management provider or Realme support about deprovisioning before enrollment. It may require a separately authorized wipe. Hardware recovery is untouched.

## Physical acceptance · Realme Narzo 70 Turbo, Android 16

Leave every box unchecked until witnessed on the target.

- [ ] Verify APK certificate, player history, assignments, attributes and XP. Check the owner component and working authorization after restart.
- [ ] Verify Private DNS and VPN edits are unavailable. Check Android always-on with lockdown off. Verify provider identity using CleanBrowsing's harmless resolver check, Google SafeSearch and youtube.com/check_content_restrictions on Wi-Fi and mobile. Verify normal site access, IPv6, screen-off, network changes and resolver failure alerts.
- [ ] Check permanent apps stay suspended before, during and after rewards. Test two daily apps across switching, Home, screen lock and reboot. Verify one 30-minute shared budget after daytime work, resuspension at exhaustion and at midnight, and no clock-change grant. Sleep remains separate.
- [ ] Reboot, unlock and check actual policies again. Check revoked monitoring permission, new installations and update recovery. Realme background controls can delay checks. No pre-unlock tunnel guarantee.
- [ ] Test wrong code, throttling across restart and offline recovery. Verify regular calls, emergency dialer without placing a call, SMS, authenticator, camera, maps, bank/UPI, school and accessibility access throughout.
- [ ] Only after the drill passes, verify strict restrictions by inspecting unavailable controls. Do not initiate a reset or attempt hardware recovery. Verify offline emergency recovery again before final reapplication.

**Limits.** DNS cannot classify encrypted images or messages. Direct addresses, independent encrypted resolvers, cached answers and unmanaged browsers can bypass it. Android can interrupt services, alarms or monitoring. Android owner and effective restriction readback are evidence of policy installation. Only physical tests can demonstrate Realme behavior. No guarantee against hardware recovery, privileged management or every bypass.
