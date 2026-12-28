# SYSTEM MAX 1.0.1 · Android 16 test and installation notes

Package `com.me.system`, version code 8. No owner enrollment, account changes, reset, root, ADB or Shizuku required for these controls.

## Update without losing progress

Download **System-MAX-8-unsigned-release** from the successful workflow. Extract the APK. An unsigned APK cannot be installed directly. Use the same private signing key and tool used for your existing installation. With the MAX signing kit, use a fresh extraction of its release directory and the existing key folder.

    python3 scripts/sign_private.py app/build/outputs/apk/release/app-release-unsigned.apk ~/SystemSigning

Do not use --first-install or create a new key. Compare the certificate fingerprint against the previous signed APK or private certificate record. Tap the signed APK on the phone and choose Update. If Android refuses, stop and check the certificate. Never uninstall or clear data to resolve a mismatch. No player database or development logic changed.

## Configure and verify

1. Verify the existing code under Settings → Trusted-person authorization. Under Settings → Protection center → Administrator and VPN, allow interruption notifications and choose Enable Device Administrator. Accept the Android prompt. Confirm the Android readback. No remote wipe or lock-screen policy is requested.
2. Use the existing Standard configuration for filtering. To restore a disconnected VPN choose Restore VPN permission, grant Android consent if requested, then Reconnect filtering VPN and enter the code. Check VPN status and resolver response. DNS filtering stays independent of rewards.
3. For automatic startup, search Android Settings for VPN. Open the gear beside System and enable Always-on VPN if offered. Keep Block connections without VPN off because System carries DNS only. User-configured Always-on remains under Android control. Turn it off in Settings for a planned long-term disconnect or after recovery.
4. To remove either protection in System, choose its disable or disconnect action and authorize it. For offline recovery use Settings → Recovery → Authorized recovery. This clears the app's selections, stops the VPN and removes the legacy administrator. Device Owner installations retain the separate MAX recovery path.

## Test coverage

The workflow checks normal navigation, retained progress and preferences, Android 16 administrator activation and removal, denied and authorized operations, VPN shutdown and reconnection, permission revocation, interruption notifications and recovery. It uses an isolated test package on a disposable emulator. Activation uses the emulator shell. External removal exercises the Android removal API outside the System authorization path. Revocation changes the emulator VPN permission. The Settings screens themselves and Realme firmware require manual verification. See the matching workflow annotations and validation reports for actual results.

On the phone, confirm that cancellation and a wrong code leave both protections running. Check the native administrator warning, external removal and VPN disconnection alerts, reconnect, reboot and offline recovery. Check calls and other essential apps. Do not make an emergency test call.

## Platform limits

[DeviceAdminReceiver](https://developer.android.com/reference/android/app/admin/DeviceAdminReceiver) permits warning text via onDisableRequested and a callback via onDisabled. Android Settings decides how to display the warning and lets the user proceed. [VpnService](https://developer.android.com/reference/android/net/VpnService) delivers onRevoke after withdrawal. Neither API gives an ordinary app a veto or a custom code prompt in native Settings. Notifications depend on Android delivery and permission. Force-stop, clearing data, OS termination or Realme background restrictions may prevent immediate alerts. Legacy administrator status cannot enforce owner-only DNS or VPN settings locks.
