# Release gates and authorized recovery

**Do not provision your everyday phone.** No owner enrollment, wipe, reset or strict activation is part of installing the candidate. Trial and debug cannot enforce policy. RC3 retains owner eligibility on the standard non-debug candidate. Never provision an ephemeral CI APK. Use a permanently signed development build for supervised tests and a personally signed release after validation. Strict mode is unavailable in the candidate. Never use debug credentials with those builds. No device test has been assumed.

## Filtering now, without enrollment

No reset is necessary for manual DNS. Open Settings → Protection center. On Realme look for **Private DNS** in Android Settings, usually under Connection & sharing. Record your original choice. Choose provider hostname, paste exactly one host below and save. This changes DNS for the device and sends DNS lookups to the provider.

- `family-filter-dns.cleanbrowsing.org` is the more restrictive **Family** filter.
- `adult-filter-dns.cleanbrowsing.org` is the **Adult** filter specified in the request. It is a distinct policy.

On Wi-Fi and mobile data separately, reopen Protection center and refresh. Check the exact host and that normal websites open. Use CleanBrowsing's official resolver check from its Help site and a benign category test supplied by the provider if available. Check the SafeSearch setting at google.com/safesearch and YouTube's content restrictions page at youtube.com/check_content_restrictions. Check Chrome's Secure DNS provider for conflicts. No explicit content is needed. A matching hostname, a policy bundle, or one test page alone does not establish blocking. If network access fails, restore your recorded DNS setting. Unmanaged Android settings are outside this app's passcode control.

## Authorized Device Owner setup

Do not proceed on a phone containing your only copy of RC1 data. Manual DNS, study, exercise and normal installation never require reset. Android generally expects Device Owner provisioning during initial setup. Eligibility of this particular phone is unknown. ADB development provisioning may be permitted on a clean device without accounts, work profiles or secondary users. Android or the manufacturer may require a reset otherwise. Never remove accounts, management or data just to force eligibility.

Only the owner of an authorized **spare test device** should continue. Prepare the personally signed testOnly development build as described in SIGNING.md. Confirm backups, a working USB connection and recovery plan. Check current owners and users first. Stop if it is already managed or you have not separately consented to provisioning.

```sh
adb shell dpm list-owners
adb shell pm list users
```

The following are manual provisioning steps, not installation instructions for everyday use. The second command grants powerful management rights. Run only with explicit informed permission. Do not retry if the device refuses enrollment.

```sh
adb install -t system-development.apk
adb shell dpm set-device-owner --user 0 com.me.system/.Admin
adb shell dpm list-owners
```

Set a trusted code under Settings → Trusted-person authorization. Confirm Device Owner readback, then open Protection center → Authorize. Choose only disposable nonessential apps. Selected games follow the daytime rule. Browsers and social sources, including Telegram, remain independent. Never select an essential contact channel. Unknown packages are excluded. Policies require the code. Recheck after updates, reinstalls or changes to default apps. Use authorized recovery before removing management.

## Before controlled testing

- [ ] Use a spare, backed-up phone. Confirm model, OS build, ownership, proof of purchase and legitimate manufacturer recovery options. Have the trusted person present with the offline code backup. Read every prompt. Provisioning requires a separate informed decision and may require a new device or erasing one. Stop before any reset.
- [ ] Use an independently signed development APK (testOnly) for initial testing. Do not publish the private key. Keep the same key for updates. Verify the original certificate and first-open date before and after a signed update. Moving from debug to a new identity is not an in-place update.
- [ ] Use Settings → Trusted-person authorization. Have the trusted person choose and confirm the code. Test a wrong entry, wait through the delay, then verify the correct one. No default or bypass code. Credential storage is a salted PBKDF2-HMAC-SHA256 digest (600,000 iterations) in backup-excluded app storage. Compromised operating systems, keyboards and physical access remain risks.
- [ ] Verify phone, SMS, emergency dialer (do not place a test emergency call), maps, banking/UPI, authenticator, camera, school, accessibility and management tools remain usable throughout. Only a short catalog of explicitly selected non-system Play games and alternate browsers is eligible. Exclude anything essential, especially school browsers. Unknown installs are left available. Review Settings after installations. Recheck defaults after every change.

## Owner-only trial

- [ ] Grant Alarms & reminders access only when testing games. Select one disposable game, confirm consent, apply, and confirm suspension from the launcher. Before strict mode run **Run recovery drill**. Check that all selected apps reopen, the network works, settings are adjustable and no System restrictions remain. A successful readback and explicit physical confirmation are required. A checkbox cannot independently prove a physical test.
- [ ] Check the shared window on two games after completing the daily objectives. In Settings → Protection center start the single continuous 30-minute window. It includes idle time. Test expiry, midnight, reboot, app restart, time/zone changes, exact alarm revocation, installation and removal. Reboot or clock events end the window conservatively. Date rollback cannot redeem an earlier day again. Device clock manipulation, forced stops, OEM alarm delays, access revocation and periods before user unlock can interrupt enforcement. No guarantee of exact or tamper-proof enforcement.
- [ ] Test Family separately on a disposable network. Start with Private DNS Automatic or a supported CleanBrowsing host, no existing Chrome management, and no needed VPN. Check DNS resolution and network recovery. Family uses family-filter-dns.cleanbrowsing.org. The originally suggested adult-filter-dns.cleanbrowsing.org is a different filter. [AdGuard's DNS provider list](https://github.com/AdguardTeam/KnowledgeBaseDNS/blob/master/docs/general/dns-providers.md) confirms both TLS endpoints. The [provider page](https://cleanbrowsing.org/filters/) was inaccessible from the build environment. Recheck before deployment. No HTTPS interception, image detection or universal filtering. Configuration restrictions do not block existing VPNs or all in-app resolvers.
- [ ] Verify chrome://policy on installed Android Chrome and test SafeSearch, strict YouTube web restrictions and Incognito. Chromium Android definitions support [ForceGoogleSafeSearch](https://chromeenterprise.google/policies/#ForceGoogleSafeSearch), [ForceYouTubeRestrict](https://chromeenterprise.google/policies/#ForceYouTubeRestrict) and [IncognitoModeAvailability](https://chromeenterprise.google/policies/#IncognitoModeAvailability). Policy delivery is not proof of enforcement. Native YouTube and other browsers are outside Chrome management. Verify optional browser suspensions and filtering remain independent during rewards.
- [ ] Only after a successful real recovery drill, an independent removal plan and explicit consent, test strict mode separately. Restrictions cover app control, uninstall, Settings factory reset, safe boot and clock settings where supported. No interference with hardware recovery. Unsupported OEM behavior and bypasses remain possible. Verify all essential functions again.

## Emergency path

Open Settings → Recovery → Authorize → enter the code → Emergency unlock. This requests removal of System suspensions, managed Chrome settings, DNS/VPN configuration restrictions, strict flags and uninstall block. Managed DNS returns to Automatic. Verify each independently, including after reboot. If any operation fails, retry authorized recovery. Do not remove management while a rollback is incomplete. Android ownership itself remains.

For a supervised testOnly installation only, after successful recovery and explicit approval, Android's development removal command is `adb shell dpm remove-active-admin --user 0 com.me.system/.Admin` for the primary user. Verify with `adb shell dpm list-owners`. Device policy or OEM restrictions can still reject it. Production removal requires legitimate management deprovisioning or manufacturer assistance and can require a separately authorized factory reset. Losing the code can prevent in-app recovery. Never rely on testOnly, ADB, or a single fallback. Do not deploy if recovery is uncertain.
