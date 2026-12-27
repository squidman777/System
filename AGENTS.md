# System engineering rules
Read PLAN.md and DEVELOPMENT_STATUS.md before changes. Work in the existing checkout. Never modify Grindlock. Stop if it appears here. One approved phase per PR. Stop after reporting it until explicit approval.
Keep the Kotlin app offline first, simple, accessible and private. Minimize dependencies. Keep policy operations separate from rewards. Never enable restrictions implicitly or automate destructive provisioning. Verify platform support and recovery on the target before claiming enforcement.
Never commit credentials, signing keys, recovery data or personal records. Never log codes or include them in backups or notifications. Preserve the signing identity for updates.
Run ./gradlew testDebugUnitTest testReleaseUnitTest lint assembleDebug and check Actions, artifacts and device results separately. Never weaken checks or invent results. Update DEVELOPMENT_STATUS.md and report PR, APK, beginner testing steps, ADB commands and limitations.
