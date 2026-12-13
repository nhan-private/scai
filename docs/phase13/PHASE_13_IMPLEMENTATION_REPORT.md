# Phase 13 — Implementation report

Version **0.6.0-beta (versionCode 8)**. Every change comes from a decision in the
[decision log](PHASE_13_AUTONOMOUS_DECISION_LOG.md). Nothing here is verified on a physical camera or
phone (**HW: NOT VERIFIED**).

## 1. Changes

| Decision | What changed | Files |
|---|---|---|
| B1 camera focus magnifier | New `Capability.FOCUS_MAGNIFY` and `FOCUS_MAGNIFY_MOVE`, detected only from the codes the camera lists. New `CameraSession.focusMagnifier(MagnifierAction)`; the default refuses with `UnsupportedByCameraException`. The Sony PTP implementation sends press (2) then release (1) through SetControlDeviceB, inside the existing busy-retry and in-flight accounting, and then asks for a property refresh. The Control → Focus card gets a "Camera focus magnifier" row (Magnify, Exit, and four arrows when listed). `ControlFeature.FOCUS_MAGNIFIER` is now Partial when the capability is present. | `core/camera/CameraSession.kt`, `core/sony/SonyCapabilityDetector.kt`, `core/sony/SonyPtpCamera.kt`, `core/sony/SonyProps.kt`, `core/camera/ControlSupport.kt`, `domain/ShootingController.kt`, `ui/AppViewModel.kt`, `ui/screens/ControlScreen.kt` |
| B3/B4/B7 names | 21 libgphoto2-named codes added to `SonyCode` with readable names for diagnostics. All control codes are in `SonyCode.buttons`, so they are never listed as editable properties. Custom-WB reason text cites the codes. | `core/sony/SonyProps.kt`, `core/camera/ControlSupport.kt` |
| C1 (Phase 08 option B) | `TransferSummary.cameraPhotoDownloading` is true while a remote-capture or body-shutter photo is being received. The monitor shows "Live view paused while the photo downloads from the camera" only on USB PC Remote or Wi-Fi PTP/IP, where the download shares the link with live view. | `core/transfer/TransferManager.kt`, `ui/screens/MonitorScreen.kt` |
| C2 (P7-K4) | Monitor pill "Camera settings could not be read · values may be out of date" while `propertiesStale`. The monitor's pills (digital zoom, download pause, stale settings) now share one column, so they stack instead of overlapping. | `ui/screens/MonitorScreen.kt` |
| D-1 (P12-K3) | `scai_library.db` v2: `hidden` column. "Clear" hides SAVED rows and deletes the others. The transfer list skips hidden rows; Library origin, the camera filter and duplicate detection still see them. | `core/transfer/TransferDatabase.kt` |
| D-2 (P12-K6) | `LocalMediaRepository.rawPreview()` applies EXIF orientation (all 8 values) to the embedded preview. It is used by both the thumbnails and the full viewer. | `core/media/LocalMediaRepository.kt`, `ui/screens/LibraryScreen.kt` |
| D-3 (P12-K11) | AutoMirrored `Sort` and `RotateRight` icons | `ui/screens/LibraryScreen.kt` |
| E1 | 0.6.0-beta (versionCode 8); release-notes entry | `app/build.gradle.kts`, `RELEASE_NOTES.md` |
| Translation | 12 new Vietnamese strings | `ui/Vi.kt` |

## 2. Tests added or changed

| Test | Kind | Covers |
|---|---|---|
| `core/sony/FocusMagnifierSimTest` (4) | SIM | Capability gating; exact key sequence; unlisted arrow refused before anything is sent; control codes are not editable properties |
| `core/transfer/TransferHistoryClearTest` (2) | TEST (Robolectric SQLite) | Clear keeps SAVED history for Library and duplicate detection; v1 → v2 migration on a real v1-schema file |
| `core/media/RawPreviewOrientationTest` (4) | TEST | All 8 EXIF orientations on a marked bitmap |
| `core/transfer/TransferStatePublishingTest` (+1) | TEST | `cameraPhotoDownloading` rises on receive and falls on failure |
| `core/camera/ControlSupportTest` (changed + 1) | TEST | Magnifier is Unsupported without the capability and Partial (never Full) with it; custom WB and Cine EI stay Unsupported |
| `ui/Phase13UiTest` (3) | Robolectric UI | Magnifier row drives the session (STEP / LEFT / EXIT); hidden without the capability; stale pill on the monitor; EN + VI screenshots |
| `SimulatedSonyCamera` | test double | Optional `magnifier` / `magnifierKeys` flags that **list** the codes; it does not pretend to magnify |

## 3. What was deliberately not done

- No magnification readback (0xD254 / 0xD22F / 0xD230), no custom-WB capture sequence, no AE/AWB lock: their behaviour is not documented (decision log B2–B4).
- No GPU path, no arbiter, no chunked capture download (C1-A, C5, C6): each needs hardware evidence first.
- No UI redesign: one new row in an existing card, and pills in the existing pill position.

## 4. Effect on live view

- The magnifier keys use the same session lock as every other command. Each press is two short SetControlDeviceB transactions plus one property read, the same cost as an AF half-press.
- The download pill and the stale pill read existing state flows. No extra work runs per frame.
- The Phase 06 live-view benchmark was run again in the full build (see the [build report](PHASE_13_BUILD_REPORT.md)).
