# Phase 08 test results

Labels:
- **[SIM]**: SCAI's real code against the scripted `SimulatedSonyCamera`, using real PTP/IP framing over loopback.
- **[TEST]**: logic or Robolectric test.
- **[HW]**: physical camera or phone. **There are no [HW] results.**

No simulator result is used to claim that a real camera works.

## 1. Totals (final full build)

See the [build report](PHASE_08_BUILD_REPORT.md).

| | Phase 07 end | Phase 08 end |
|---|---|---|
| Tests | 358 | 381 |
| Passed | 357 | 380 |
| Failed | 0 | 0 |
| Skipped | 1 (manual simulator tool) | 1 (same) |

**One failure seen during Phase 08:** `LiveViewSchedulingSimTest.nonBusyErrorNoLongerCapsAtFourFps`, a Phase 06 timing test.
- It failed once in a full build: 26.5 fps against a threshold of 27, with lint running in parallel.
- It then passed 3/3 times alone and in the following full builds.
- It is not ignored: it is recorded as known issue P8-K10.

## 2. New tests

| Test | Kind | Brief §9 category | Checks | Result |
|---|---|---|---|---|
| `StorageSpaceTest.lowSpaceWithACardCopyIsNotSavedAndSaysWhere` | [TEST] | Android storage | File not kept; FAILED with "Not enough free space … camera card"; no partial file | Pass |
| `…lowSpaceWithTheOnlyCopyRefusesToReadIt` | [TEST] | Android storage | "Phone only" + full phone: `InsufficientStorageException`, nothing marked saved | Pass |
| `…enoughSpaceOrUnknownSpaceSavesNormally` | [TEST] | Android storage | Unknown free space (SAF) or enough space saves normally | Pass |
| `…onlyCopyStaysInTheCameraBufferUntilThereIsRoom` | [SIM+TEST] | Remote capture, interrupted recovery, storage | SonyPtpCamera → TransferManager → private library. While full: both RAW and JPEG stay in the camera buffer. With room: both are saved and the buffer is empty | Pass |
| `…organiseByDateIsStoredAndUsesDateFolders` | [TEST] | Android storage | Setting persists; `yyyy-MM-dd` folder name; the library recognises date folders | Pass |
| `CardMediaSimTest.deleteIsOfferedOnlyWhenTheCameraListsDeleteObject` | [SIM] | Media transfer | No capability, nothing sent to the camera | Pass |
| `…deletedFileIsGoneFromTheCameraAndTheList` | [SIM] | Media transfer | Deleted on the camera and in the list; diagnostics say "DeleteObject offered: yes" | Pass |
| `…cameraThatAnswersOkButKeepsTheFileIsReportedAsNotDeleted` | [SIM] | No faked success | OK answer, but file still listed → error | Pass |
| `…protectedFileIsNotSentForDeletion` | [SIM] | User data safety | No DeleteObject sent | Pass |
| `…staleListingNeverDeletesADifferentFile` | [SIM] | User data safety | Another file at the same handle is not touched | Pass |
| `…largeFileStreamsByteForByteWithoutBufferingTheWholeFile` | [SIM] | Large file, memory | 96 MB: SHA-256 identical; first data after 64 KB; heap growth ≈ 2–3 MB | Pass |
| `CaptureDuringLiveViewSimTest.captureTransferWhileLiveViewRuns` | [SIM] | Performance | Measures the live-view gap during a capture transfer (§3) | Pass (measurement) |
| `MediaSupportTest` (5) | [TEST] | Compatibility | FULL / PARTIAL / UNSUPPORTED rules for the 9 features; nothing marked hardware-verified | Pass |
| `NoticeTranslationTest` (5) | [TEST] | UI language | Counts and names kept; nested reasons, storage and multi-sentence notices translated | Pass |
| `VerificationTest.heifAndMtsSignaturesAreChecked` | [TEST] | RAW/JPEG/HEIF | HEIF `ftyp` and MTS sync checks accept valid files and reject invalid ones | Pass |

## 3. Brief §9 coverage

| Category | Tests | Hardware |
|---|---|---|
| Remote capture | `SonyPtpCameraSimulationTest`, `RemoteShootingProtocolTest` (6), `BurstOrderingTest`, `RemoteApiSimulationTest` (7), new storage capture test | NOT VERIFIED |
| Video recording | `VideoProtocolTest` (10), `VideoControllerTest` (8) | NOT VERIFIED |
| Media transfer | `TransferManagerTest` (13), `MediaPersistenceTest` (7), `CardMediaSimTest` (6) | NOT VERIFIED |
| Large files | `largeFileStreams…` (96 MB) | NOT VERIFIED |
| RAW / JPEG / HEIF | `rawFilesAreSavedWithTiffSignature`, `VerificationTest` (5) | **No real camera file tested** |
| Android storage | `TransferManagerTest` (private library), `StorageSpaceTest` (5) | Gallery / SAF: NOT VERIFIED (device needed) |
| Duplicate files | `identicalContentIsDetectedAsDuplicate`, `sameCameraFileIsNotTransferredTwice` | NOT VERIFIED |
| Interrupted transfer recovery | `MediaPersistenceTest` (disconnect / resume / app restart), `onlyCopyStays…` | NOT VERIFIED |
| Memory and performance | `largeFileStreams…`, `CaptureDuringLiveViewSimTest`, Phase 06 engine benchmark | NOT VERIFIED |
| Regression | Full suite, 381 tests | – |
| Static analysis | Lint: see build report | – |
| APK build | See build report | Not installed on a phone |

## 4. Measurements [SIM]

Sizes and link speeds are assumptions. Raw files are in `benchmarks/`.

| Measurement | Standalone run | Inside the final full build |
|---|---|---|
| Live-view gap, 32 MB shot at 35 MB/s | 667 ms | 705 ms |
| Live-view gap, 32 MB shot at 8 MB/s | 2870 ms | 2880 ms |
| Live-view gap, 0.4 MB shot | 36 ms | 48 ms |
| 96 MB card file, heap growth | 2.0 MB | 2.6 MB |

## 5. Hardware

| Camera / phone | Firmware | Result |
|---|---|---|
| Sony FX30 | – | **NOT VERIFIED** |
| Any other body | – | **NOT VERIFIED** |
| Android phone (MediaStore, SAF) | – | **NOT VERIFIED** |

Hardware procedure: [handoff §2](PHASE_08_NEXT_PHASE_HANDOFF.md).
