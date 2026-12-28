# Phase 13 — Build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

| Item | Result |
|---|---|
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks --continue` |
| Result | **BUILD SUCCESSFUL** in 17 m 6 s (105 tasks) |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21; compileSdk / targetSdk 36, minSdk 29 |
| Version | **0.6.0-beta, versionCode 8** (from 0.5.2-beta / 7), confirmed with `aapt2 dump badging` |
| Release APK | `app-release.apk`, 3,689,616 bytes, SHA-256 `b0adfc9bdd62bd2014d3b1394e2f688fc7bda59cf4a1b0f1098c39eedab2ee14` |
| Signing | `apksigner verify`: certificate SHA-256 `e335aa96…b76a7`, **the same as every earlier build**, so it installs over 0.5.x |
| Debug APK | 65,150,001 bytes (unminified, includes test tooling) |
| Tests | 480: 479 passed, 0 failed, 1 skipped |
| Lint | **0 errors**, 51 warnings, 9 hints (same as Phase 12) |
| Dependencies | none added |
| Permissions | none added |
| Database | `scai_library.db` v1 → **v2** (`ALTER TABLE … ADD COLUMN hidden`); migration tested |

The release APK has the same byte size as Phase 12, but a different hash and version: the new code
fits in the same compressed size after R8.

**Not done:** install on a physical phone (none attached), and any camera test.

**Signing key (D14):** the release keystore is still only in this session's temporary storage. See the
handoff, §2.
