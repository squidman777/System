# RC4 · Absolute Lock

Testing candidate. No Realme acceptance yet. Use the matching Actions run for test outcomes, VPN probe response codes and screenshots. A successful UDP response proves a transport path only. SERVFAIL indicates unavailable filtering. No explicit material is needed.

## Install safely

1. Keep RC3 installed. Use **System-RC4-side-by-side** (Trial) to test Standard without changing RC3 or its data. Extract and tap the APK or run `adb install app-trial.apk`. Trial has a separate database and no owner receiver. Only run one VPN.
2. **System-RC** uses the original app ID. Test APKs use temporary keys. Compare the SHA-256 certificate of the installed base APK and candidate with `apksigner verify --print-certs FILE.apk`. Find the original with `adb shell pm path com.me.system` then `adb pull PATH base.apk`. Only if they match use `adb install -r app-candidate.apk`. Never uninstall to fix a mismatch. A lost key prevents an in-place update. No cross-install player transfer is included.
3. For a permanent identity use **System-private-signing-kit**, the Python tool and signing commands in RC3.md. Back up the private directory offline. Never provision the CI candidate or trial. Only the privately signed testOnly development and release APKs are intended for managed testing and use.

## Standard · no reset

1. Settings → Protection center → Configure protection. Choose Standard. Have the trusted person create and privately back up a unique passphrase. No master password exists. Each protected request uses fresh verification, salted PBKDF2-HMAC-SHA256 and persistent escalating delays. The prompt expires after 90 seconds, queued verification after 30 seconds. Security changes use the selected settings at confirmation.
2. Choose Automatic in Android Private DNS. Grant VPN access and notifications. Keep Family recommended, or choose Adult. Disable browser Secure DNS for this test. Granting VPN can replace another VPN. Avoid lockdown.
3. Tap eligible installed apps to cycle Permitted → Always blocked → Daily. Keep all essential tools permitted. Only reviewed packages from Play and system YouTube qualify. Unknown installs stay available. Signer changes require review. Default browsers are excluded. Review after role changes. Never select a school or essential contact app.
4. For app limits enable System under Accessibility and Usage access. Android may restrict sideloaded services. Review the app source and permissions before granting. Accessibility receives window package changes and sends Home on a denied launch. Usage access checks recent foreground transitions. No nodes, messages or browsing history are saved. Android may briefly display the app. Alerts link to System. Confirm the current schedule and selections, then Apply and enter the administrator code. Tap Verify protection.
5. Standard permits native revocation, uninstall, force stop and VPN shutdown. It cannot require a System code inside Android Settings. Allow background activity and startup on Realme if offered. Restart after unlock is best effort. A stopped process cannot reliably warn about its own death.

## Scope

The split tunnel routes UDP DNS to virtual IPv4/IPv6 resolvers. Each request uses authenticated DNS-over-HTTPS (TCP 443) with DNS-over-TLS fallback (TCP 853) to the same CleanBrowsing profile only. The physical network resolves the fixed doh.cleanbrowsing.org bootstrap name. Family uses family-filter-dns.cleanbrowsing.org and Adult uses adult-filter-dns.cleanbrowsing.org. Addresses and hostnames cross-checked against [AdGuard's provider list](https://adguard-dns.io/kb/general/dns-providers/). No plaintext upstream retry or local query cache. Android and browsers can cache answers. Large or TCP DNS requests may fail. Other DNS destinations, direct IPs, embedded encrypted resolvers, existing connections and encrypted social content are outside coverage. No TLS interception or image classification. Network transitions can interrupt queries. Check actual filtering after switches.

The shared 30 minutes uses elapsed foreground slices. An interrupted slice can cost up to ten seconds. The original time zone and network time or same-boot elapsed anchor gate new days. Inconsistent dates and unavailable time after reboot may delay access. App switching, split screen, missed accessibility events, floating windows and OEM power controls can cause errors. Scheduled rest counts. Health changes stay available. Reduced commitments require approval for access only. Sleep is separate. Daily eligibility never removes permanent restrictions.

## Managed and offline recovery

Follow RC3.md for read-only eligibility checks and authorized testOnly provisioning on a clean spare device. A configured phone may be ineligible. Stop on refusal. No reset is required for Standard. In RC4 select Managed in the wizard, grant alarm access for daily limits, select managed DNS and optionally a consented always-on VPN without lockdown. Apply with the trusted person. Confirm Android DNS, VPN settings locks and actual suspensions. Check chrome://policy for ForceGoogleSafeSearch, ForceYouTubeRestrict, IncognitoModeAvailability and DnsOverHttpsMode. Chromium Android policy definitions support these keys. DPM bundle readback cannot confirm Chrome applied them. YouTube web policy does not guarantee native app behavior.

Disconnect the network. Settings → Recovery → Authorized recovery. Enter the code. Confirm VPN stops, managed DNS returns to Automatic, Chrome policies clear, apps reopen and Settings controls return. Retry if incomplete. Android grants can be revoked separately. Ownership remains. For testOnly after recovery and explicit approval use `adb shell dpm remove-active-admin --user 0 com.me.system/.Admin`, then `adb shell dpm list-owners`. Production removal requires authorized deprovisioning or manufacturer support and may require a separately approved reset. Never enroll without a working exit plan.

Before strict mode run the wizard's recovery drill on the actual release installation with a real policy. Check essential access manually, reapply managed protection, then separately confirm consent only if safe. Strict adds app control, uninstall, date/time, safe boot and Settings reset restrictions where supported. Hardware recovery remains available.

## Realme Android 16 acceptance · pending

- [ ] Confirm original data and signing identity. Check A/B sets, weekly readiness, rest days, injury pause and retained history after restart.
- [ ] Run the CleanBrowsing resolver check from the provider's site and check Google SafeSearch and youtube.com/check_content_restrictions. Test Wi-Fi, mobile, IPv6, screen off, reboot/unlock and app update. Verify no unexpected DNS on a controlled test network. A provider name alone proves no blocking.
- [ ] Test VPN revocation, resolver outage, Accessibility and usage revocation, failure alerts and reconnection. Verify Android's actual state.
- [ ] Test permanent and daily app launches before and after daytime completion. Switch apps, pause on Home, lock, restart, exhaust the shared budget and change clock/zone. Verify no second grant. Check midnight. Recheck permanent apps and DNS throughout.
- [ ] Test incorrect codes, retry after restart, expiry, rotation and offline recovery. Verify phone, SMS, emergency dialer without calling, school apps, UPI, bank, authenticator, camera, maps and accessibility throughout.
- [ ] On a separately authorized managed test device check DPM readback, browser behavior, exclusions, recovery drill and owner removal. Keep strict off until all gates pass.
