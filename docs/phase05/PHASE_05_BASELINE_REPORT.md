# Phase 05 baseline report (before any Phase 05 change)

Recorded at commit `83152b0` (end of Phase 04), branch `claude/admiring-franklin-822ujj`, working tree clean.

## Build and tests

| Check | Result |
|---|---|
| `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug` | BUILD SUCCESSFUL |
| Unit + Robolectric tests | 256 tests in 45 suites: 255 pass, 1 skipped by design, 0 failures, 0 errors |
| Lint | 0 errors, 51 warnings, 7 hints |
| Release APK | 3,378,320 bytes, signed (certificate SHA-256 `e335aa96…76a7`) |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, Java 17, minSdk 29, targetSdk 36, single `:app` module |

## Functionality at baseline

All camera functionality is implemented against simulators only. **No feature has been run on a physical camera** (Phase 04 testing strategy L6 never done).
- USB PC Remote (`SonyPtpCamera`): live view, capture with direct transfer, properties, recording, touch AF, MF drive. Simulator-tested.
- PTP/MTP card access (`PtpCardSession`): browse and import. Simulator-tested.
- Wi-Fi PTP/IP (`SonyPtpCamera`) and Wi-Fi Remote API (`RemoteApiCamera`). Simulator-tested.
- USB Streaming via Camera2 EXTERNAL (`ExternalVideoSource`) and Bluetooth LE remote (`SonyBleRemote`). Not testable without hardware.
- Monitoring tools, scopes, LUTs, transfer queue with verification, library, settings, diagnostics export. Robolectric and unit tests.

## Known defects at baseline (from Phase 04 review)

| ID | Defect | Severity |
|---|---|---|
| P4-5 | Compatibility screen says "Remote live view is ~VGA–XGA JPEG" and shows live view as **Fully supported** for every model with a declared connection | Medium (overclaim) |
| P4-6 | `Support` enum has no "not yet verified" state | Medium |
| P4-1 | Every property-changed event triggers a full 0x9209 read; contention during live view is unmeasured on hardware | Open (D3), not in Phase 05 scope |
| Live view ~4 fps on the user's hardware | Unresolved (R1–R6). Phase 05 adds measurement only | Open |
| D14 | Release keystore exists only in the session scratchpad | Open (user decision) |

## Architecture versus code at baseline

| Phase 04 element | State at baseline |
|---|---|
| M01 identification / adapter choice | Inline in `ConnectionManager.openUsbSession` and `connectWifi` |
| M02 `CameraProfile`, four verification states | Missing |
| M03 registry (JSON asset, verified overrides) | Kotlin table `CameraDatabase` with FULL/PARTIAL/CAMERA/PLATFORM |
| Adapter descriptors | Missing |
| M17 telemetry export v2, limiting-stage classifier | Missing (free-text diagnostics only) |
| Structured logging | Plain messages only |
| WP1 adaptive scheduler, WP3 arbiter, WP5 pipeline split | Not started (planned for later phases) |
