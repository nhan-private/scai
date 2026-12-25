# Phase 17 — Release readiness matrix

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

SCAI 0.6.4-beta (versionCode 12). Status categories exactly as the Phase 17 brief defines them:

- **IMPLEMENTED AND VERIFIED**: implemented, and verified on physical hardware. **No feature qualifies**: SCAI
  has never been run on a phone connected to a Sony camera.
- **IMPLEMENTED — SOFTWARE VERIFIED**: the feature is self-contained in the app, and automated tests check
  its result. Examples: an algorithm, a parser, storage logic.
- **IMPLEMENTED — HARDWARE NOT VERIFIED**: the code path exists and passes the simulator or unit tests, but
  it depends on a real camera, phone or codec that was never tested.
- **PARTIALLY IMPLEMENTED**, **NOT IMPLEMENTED**, **UNSUPPORTED** (a protocol or platform limit, with
  evidence), **BLOCKED** (needs something unavailable here).

A UI existing does not count as "implemented"; each row cites the evidence.

## A. Connectivity
| Feature | Status | Evidence | Limitation / remaining work |
|---|---|---|---|
| USB-C PTP "Remote Shooting" | IMPLEMENTED — HARDWARE NOT VERIFIED | USB transport unit tests with fake pipes; PTP parsing; simulator over PTP/IP shares the same PTP layer | first FX30 USB session |
| USB MTP (card import) | IMPLEMENTED — HARDWARE NOT VERIFIED | `CardMediaSimTest` | — |
| USB Streaming / UVC monitoring | IMPLEMENTED — HARDWARE NOT VERIFIED | Android camera2 external-camera path; only compiled and screen-rendered | depends on the phone supporting UVC |
| Wi-Fi PTP/IP | IMPLEMENTED — HARDWARE NOT VERIFIED | full app graph against the simulator (`AppIntegrationTest`, `CrossModuleQaTest`) | Access Authen. must be Off on the camera (SSH-based auth is Sony-only) |
| Wi-Fi Remote API (older bodies) | IMPLEMENTED — HARDWARE NOT VERIFIED | `RemoteApiSimulationTest`; Phase 16 cleartext fix + LAN-only guard | — |
| Bluetooth LE remote (shutter/record/AF) | IMPLEMENTED — HARDWARE NOT VERIFIED (experimental) | community-documented commands; no BLE test possible | Sony publishes no protocol |
| Camera identification (83 models) | IMPLEMENTED — SOFTWARE VERIFIED | `CameraIdentificationTest` (Phase 15 prefix bug fixed) | identity of real bodies NOT VERIFIED |
| Capability detection | IMPLEMENTED — HARDWARE NOT VERIFIED | `SonyCapabilityDetectorTest`, personas | real property tables differ per body/firmware |
| Connection recovery (bounded, user-intent aware) | IMPLEMENTED — HARDWARE NOT VERIFIED | `ConnectionRecoveryTest` (4), `ConnectionStabilityTest` | real unplug/AP loss timings |
| Camera switching | IMPLEMENTED — HARDWARE NOT VERIFIED | `CrossModuleQaTest` (ILCE-7M4 → ILCE-1 persona, tools kept) | — |

## B. Live view
| Feature | Status | Evidence | Limitation |
|---|---|---|---|
| Initialization / frame reception / adaptive pull | IMPLEMENTED — HARDWARE NOT VERIFIED | `LiveViewSchedulingSimTest`, `PtpPullSchedulerTest` | the ~4 fps FX30 report is unexplained until a diagnostics export exists |
| JPEG decode, buffer reuse, latest-frame-wins | IMPLEMENTED — SOFTWARE VERIFIED | `FrameBufferPoolTest`, `LiveViewMemorySimTest`, zero steady-state allocations asserted | phone decode speed NOT VERIFIED |
| Rendering / FPS / latency | IMPLEMENTED — HARDWARE NOT VERIFIED | host benchmarks only (Phase 06/14) | no phone numbers |
| Long-session stability | IMPLEMENTED — HARDWARE NOT VERIFIED | `LongSessionSoakTest` | battery/thermal unmeasured |
| Reconnection | IMPLEMENTED — HARDWARE NOT VERIFIED | integration tests resume live view after drop | — |

## C. Photography controls (all gated by what the camera reports)
| Feature | Status | Evidence | Limitation |
|---|---|---|---|
| Shutter release, half-press AF | IMPLEMENTED — HARDWARE NOT VERIFIED | simulator round trip | — |
| ISO, aperture, shutter speed, exposure comp. | IMPLEMENTED — HARDWARE NOT VERIFIED | set + read-back verification; refusal shown | — |
| Exposure mode P/A/S/M/Auto | IMPLEMENTED — HARDWARE NOT VERIFIED (read; write if camera allows) | Phase 11 | many bodies set mode only with the dial |
| Focus mode, focus area, touch AF | IMPLEMENTED — HARDWARE NOT VERIFIED | Phase 07/11 | — |
| Focus magnifier (camera-side) | IMPLEMENTED — HARDWARE NOT VERIFIED | gated on 0xD2CB/0xD2CC being listed (libgphoto2-documented) | — |
| White balance preset / Kelvin / WB shift | IMPLEMENTED — HARDWARE NOT VERIFIED | Phase 07 | custom WB capture UNSUPPORTED (no known command) |
| Metering, drive mode, self-timer, burst | IMPLEMENTED — HARDWARE NOT VERIFIED | Phase 07/08 | — |
| Image quality / file format / size / aspect | IMPLEMENTED — HARDWARE NOT VERIFIED | `PhotoSettingsProtocolTest` | — |
| Exposure lock (AEL) | UNSUPPORTED | only an indication property is known | — |

## D. Video controls
| Feature | Status | Evidence | Limitation |
|---|---|---|---|
| Record start/stop with confirmed state | IMPLEMENTED — HARDWARE NOT VERIFIED | `VideoProtocolTest`, integration | — |
| Recording setting (resolution/fps/bitrate), codec/format, Picture Profile | PARTIALLY IMPLEMENTED | values selectable but shown as "Code 0x…" | needs FX30 export to name codes |
| S-Log2/3, S-Cinetone, gamma | UNSUPPORTED | no property reporting the gamma is known | — |
| Cine EI, Cine EI Quick, Base ISO, project frame rate | UNSUPPORTED | no documented property code | — |
| S&Q | PARTIALLY IMPLEMENTED | modes selectable; S&Q frame rate property unknown | — |
| Exposure index (EI) | IMPLEMENTED — HARDWARE NOT VERIFIED | shown when reported | — |

## E. Monitoring
| Feature | Status | Evidence |
|---|---|---|
| Zebra (+ low zebra), highlight/shadow warning | IMPLEMENTED — SOFTWARE VERIFIED | `MonitoringAccuracyTest` (exact thresholds) |
| False colour | IMPLEMENTED — SOFTWARE VERIFIED | band mapping tests |
| Focus peaking (+ noise filter, colour, sensitivity) | IMPLEMENTED — SOFTWARE VERIFIED | edge/noise tests |
| Luma / RGB / per-channel histograms | IMPLEMENTED — SOFTWARE VERIFIED | exact counts |
| Waveform, RGB parade, vectorscope | IMPLEMENTED — SOFTWARE VERIFIED | Phase 10 accuracy tests (known patterns) |
| Composition guides, safe areas, custom frames | IMPLEMENTED — SOFTWARE VERIFIED | geometry tests |
| Digital zoom, desqueeze, rotate/flip, sharpening, screen lock | IMPLEMENTED — SOFTWARE VERIFIED | geometry + equivalence tests |
| All of the above at phone frame rates | IMPLEMENTED — HARDWARE NOT VERIFIED | host: "all on + LUT" is near the 30 fps budget |
| GPU acceleration | NOT IMPLEMENTED | deferred: shaders cannot be tested here |

## F. LUT and colour
| Feature | Status | Evidence |
|---|---|---|
| .cube import + validation (3D size 2–256, 1D up to 65 536; BOM; line-numbered errors) | IMPLEMENTED — SOFTWARE VERIFIED | `Phase10ScopesLutTest`, `LutBomTest` |
| Library: rename, favourite, category, search, delete | IMPLEMENTED — SOFTWARE VERIFIED | `Phase10LutLibraryTest`; dialog UI test ignored (P15-K8) |
| Preview, intensity, before/after | IMPLEMENTED — SOFTWARE VERIFIED | pipeline tests; Phase 17 double-LUT preview fix (`LutPreviewSourceTest`) |
| No double transform (LUT replaces log view) | IMPLEMENTED — SOFTWARE VERIFIED | pipeline code + tests |
| Colour-space awareness of Picture Profiles | PARTIALLY IMPLEMENTED | user chooses the input profile; camera gamma cannot be read (see D) |
| .3dl / other LUT formats | NOT IMPLEMENTED | — |

## G. Remote shooting and media
| Feature | Status | Evidence |
|---|---|---|
| Capture → transfer → verify → MediaStore save | IMPLEMENTED — HARDWARE NOT VERIFIED | byte-exact simulator tests; real MediaStore on a phone NOT VERIFIED |
| Interrupted transfer never shown as saved | IMPLEMENTED — SOFTWARE VERIFIED | `CrossModuleQaTest.linkDropDuringTransferIsNeverReportedAsSaved`, Phase 08 tests |
| Duplicates, storage-full, temp cleanup | IMPLEMENTED — SOFTWARE VERIFIED | Phase 08/12 tests |
| Media browser (filters, search, sort, albums, favourites) | IMPLEMENTED — SOFTWARE VERIFIED | `MediaQueryTest`, `LibraryRepositoryTest` (50 000-item library) |
| JPEG viewing | IMPLEMENTED — HARDWARE NOT VERIFIED | Robolectric |
| HEIF (Sony 4:2:2 10-bit) viewing | IMPLEMENTED — HARDWARE NOT VERIFIED | depends on phone codec |
| RAW (.ARW) | PARTIALLY IMPLEMENTED | embedded preview only (Android has no ARW decoder) |
| MP4 XAVC S / HS playback | IMPLEMENTED — HARDWARE NOT VERIFIED | depends on phone codec |
| MTS / MXF playback | UNSUPPORTED | not playable by Android `VideoView` |
| Card delete (MTP) | IMPLEMENTED — HARDWARE NOT VERIFIED | confirmed-only deletes in simulator |

## H. Android integration
| Feature | Status | Evidence |
|---|---|---|
| Permissions (minimum set, per API level) | IMPLEMENTED — SOFTWARE VERIFIED | Phase 16 permission report, `ConnectionPolicyTest` |
| Lifecycle / background / foreground service | IMPLEMENTED — HARDWARE NOT VERIFIED | `LifecycleAndStateSyncTest` |
| Memory pressure | IMPLEMENTED — SOFTWARE VERIFIED | `MemoryTrimTest` |
| Security (LAN-only HTTP, no backup/transfer of private data, one exported activity) | IMPLEMENTED — SOFTWARE VERIFIED | `LocalAddressTest`, `ManifestSecurityTest` |
| Crash log + diagnostics export (serial masked) | IMPLEMENTED — SOFTWARE VERIFIED | Phase 16 tests |
| English / Vietnamese UI | IMPLEMENTED — SOFTWARE VERIFIED | `TranslationCoverageTest` (new), screenshots |

## I. Benchmarks
| Item | Status |
|---|---|
| Monitor+ side-by-side comparison | BLOCKED (needs FX30 + phone + Monitor+) |
| Phone FPS / latency / battery / thermal | BLOCKED (no phone/camera) |

## Release assessment
**Not ready for a general release; suitable as a private beta for hardware testing.** There is no
open Critical or High software defect. However, the product's main purpose (live view and control of a
real Sony camera) has zero hardware verification. The single release blocker is the first FX30 session
(Phase 15 runs 1–16 + Phase 16 runs 17–22).
