# Phase 08 build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

## 1. Final build

Command (clean rerun of every task, signed release):

```
./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks
```

| Item | Result |
|---|---|
| Result | **BUILD SUCCESSFUL** in 11 m 24 s (105 tasks executed) |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21, minSdk 29, targetSdk 36 |
| Version | 0.5.2-beta (code 7), **not bumped** (decision still open, see Phase 07 handoff §5) |
| Debug APK | 64,379,953 bytes |
| Release APK | 3,460,240 bytes (Phase 07: 3,443,856; +16 KB) |
| Release SHA-256 | `ced8deec315ad5237a4f71acb4e05aac37e6ad79c5a7073c48f182a7bf62f2e0` |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` (same as Phase 05–07, so it updates an installed build in place) |
| Unit tests | 381: 380 passed, 0 failed, 1 skipped (manual simulator tool, as before) |
| Lint | 0 errors, 50 warnings, 7 hints (same as Phase 07) |
| New dependencies | None |
| New permissions | None |

Signing passwords were read from a local file into environment variables and never printed or committed.

**The APK was not installed on a phone and not run against a camera.** Every result below comes from unit tests, Robolectric and the camera simulator on this computer.

## 2. Earlier builds in this phase

| Build | Result | Note |
|---|---|---|
| 1st | Passed | Ran while I was still editing sources, so not used as the result |
| 2nd | **Failed** | `LiveViewSchedulingSimTest.nonBusyErrorNoLongerCapsAtFourFps` measured 26.5 fps against its 27 fps threshold, with lint running in parallel. The test then passed 3/3 alone and in both later full builds. The threshold was **not** lowered; logged as P8-K10 in the known issues |
| 3rd | Passed | 381 / 0 failed / 1 skipped; lint 51 warnings (one new `UsableSpace` warning in `MediaWriter`) |
| 4th (final) | Passed | After switching the free-space check to `StorageManager.getAllocatableBytes`: lint back to 50 warnings, 0 `UsableSpace` |

## 3. Changed source files (Phase 08)

| File | Change |
|---|---|
| `core/transfer/TransferManager.kt` | Free-space check before every save; the only copy of a capture stays in the camera buffer when the phone is full; `InsufficientStorageException`; date-folder date passed to the writer |
| `core/transfer/MediaWriter.kt` | Optional `yyyy-MM-dd` subfolder (Gallery and chosen folder); `availableBytes()` via `getAllocatableBytes` |
| `settings/Settings.kt` | `TransferSettings.organizeByDate` (default off) |
| `core/media/LocalMediaRepository.kt` | Lists files in date subfolders |
| `core/camera/CameraSession.kt` | `Capability.CONTENT_DELETE`; `deleteMedia` refuses by default |
| `core/sony/PtpCardSession.kt` | Verified `DeleteObject` (file re-checked before, absence confirmed after); protected files refused; MTP diagnostics lines |
| `core/camera/MediaSupport.kt` | New: per-feature media support table (9 features, 4 states) |
| `core/connection/ConnectionManager.kt` | Media support table in the diagnostics export |
| `domain/MediaController.kt` | `deleteFromCard` |
| `ui/AppViewModel.kt` | Delete-from-camera action; count of files not yet saved |
| `ui/screens/LibraryScreen.kt` | Delete button (only when the camera offers it) and confirmation dialog; "on phone" badge on camera thumbnails |
| `ui/screens/SettingsScreen.kt` | "Organise by date" switch |
| `ui/I18n.kt`, `ui/Vi.kt` | Vietnamese for Phase 08 text and for transfer notices with numbers or file names |
| Tests | `SimulatedSonyCamera` card/MTP mode; new `CardMediaSimTest`, `StorageSpaceTest`, `MediaSupportTest`, `NoticeTranslationTest`, `CaptureDuringLiveViewSimTest`; one new `VerificationTest` case |

No screen layout, navigation, theme or animation changed.

## 4. Live view regression check (Phase 06 engine benchmark) [SIM]

Taken inside the final full build, with lint running in parallel. Raw file: `benchmarks/engine-after-phase08.txt`.

| Scenario | Phase 07 (displayed fps) | Phase 08 (displayed fps) |
|---|---|---|
| L1 instant camera | 182.0 | 171.4 |
| L2 33 ms GetObject | 29.6 | 29.4 |
| L3 busy answers | 29.0 | 28.8 |
| L4 GeneralError answers | 29.0 | 28.8 |
| L5 66 ms camera | 14.8 | 14.6 |
| L6–L8 | 28.4–28.8 | 28.2–28.8 |
| L9 / L10 | 23.2 / 29.6 | 23.4 / 29.4 |
| L11 instant camera + all tools (CPU-bound stress) | 95.4–109.8 | 92.4 |

- **L2–L10:** within run-to-run variation.
- **L1 and L11** are CPU-bound on this 4-core computer and move with parallel load. L11 (92.4) is inside the range seen across Phase 06 runs. Phase 08 did not change the live-view, decode, overlay or display path.
- Control benchmark (Phase 07) in the 3rd build: commands during live view 24.2 / 15.6 / 13.9 fps for C1–C3, 10/10 commands applied, similar to Phase 07.

## 5. New Phase 08 measurements [SIM]

| Measurement | Result |
|---|---|
| Longest live-view gap while a 0.4 MB shot is transferred | 48 ms |
| Same, 24 MB ARW + 8 MB JPEG at an assumed 35 MB/s | 705 ms |
| Same, at an assumed 8 MB/s | 2880 ms |
| 96 MB card file over PTP/IP loopback | 0.83 s, byte-identical, 9 progress updates, first data after 64 KB, heap growth 2.6 MB |

Link speeds are assumptions, not FX30 figures. Raw files: `benchmarks/capture-during-liveview-fullbuild.txt`, `benchmarks/card-large-file.txt`.
