# 07 · Test results and verification

Detail: [RELEASE](../../RELEASE.md), [TESTING](../../TESTING.md) (0.4.0 report, scenario table), [INTEGRATION](../../INTEGRATION.md), [PHASE1_DIAGNOSTICS §Tests](../PHASE1_DIAGNOSTICS.md#tests), benchmark outputs [M1](../LIVE_VIEW_BENCHMARK_OUTPUT.txt) / [M2](../LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt).

## 1. What "tested" means in this project

| Level | Used? | What it proves |
|---|---|---|
| Unit tests (JVM) | Yes | Parsing, value tables, analysis maths, state machines |
| Simulator tests (JVM): real `PtpIpTransport`/`PtpSession`/`SonyPtpCamera` or `RemoteApiCamera` against **simulated cameras** written by the same author from libgphoto2 + Sony help text | Yes | That SCAI's code is internally consistent. **The simulators cannot reveal how a real Sony body behaves** |
| Robolectric (storage, UI renders, Roborazzi screenshots) | Yes | Navigation and rendering. Robolectric has **no real MediaProvider**, which is why the B3 Critical bug slipped through |
| Android emulator (Android 10 x86_64, software CPU, simulated camera over Wi-Fi PTP/IP) | Once (STEP 10) | Install, launch and the workflows below on a real Android framework |
| Physical phone | **Never** | – |
| Real Sony camera (any model, any connection) | **Never** | – |
| USB (PTP or MTP) on a real device | **Never**: no USB device was available | – |
| Bluetooth over the air | **Never** | – |
| UVC / HDMI capture | **Never** | – |

## 2. Automated test history (VERIFIED)

| Point | Tests | Result |
|---|---|---|
| STEP 0 (0.4.0) | 46 | 46 pass |
| STEP 4 | 167 | pass |
| STEP 9 | 246 | pass |
| STEP 10 (0.5.0) | 248 | 247 pass, 1 skipped by design (`SimulatorServer`, only active with `SCAI_SIM_MINUTES`) |
| **0.5.2 + benchmarks (latest full run)** | **256** | **255 pass, 1 skipped, 0 fail** |
| Lint | – | 0 errors. Warnings reported as 50 / 51 / 59 at different points (style, Kotlin extensions, newer dependency versions) |

Main suites:
- `PtpParsingTest`, `SonyPtpCameraSimulationTest`, `RemoteApiSimulationTest`
- `TransferManagerTest` (Robolectric), `VerificationTest`, `AnalysisTest`
- `UiScreenshotTest` (Robolectric), `MotionTest`
- Integration matrix tests (STEP 9)

Test-only benchmarks (no app code changed): `LiveViewBottleneckBenchmark` (E1–E7) and `LiveViewPathsBenchmark` (pipeline, USB, Remote API).

## 3. Emulator install test, STEP 10 (VERIFIED on the emulator; camera simulated)

| Workflow | Result |
|---|---|
| Install + launch (`am start -W`) | OK, no crash/ANR. Launch 8–9 s under software emulation (says nothing about phones) |
| Connect via Connect → Wi-Fi → address → Probe | OK (PTP/IP to the host simulator) |
| Live view + histogram + exposure strip | Shown. ~6,000 frames across connect, capture, REC, background and foreground, with no crash |
| ISO change | OK (simulator read-back) |
| RAW+JPEG capture → Gallery | **Failed** (Critical B3). After the fix, saved to Pictures/SCAI and verified |
| REC start/stop + tally | OK |
| Background/foreground | Live-view traffic stopped after HOME and resumed on return |
| Library | Lists 2 files. Thumbnails blank (simulator "photos" are random bytes) |

Release APK 0.5.0-beta: SHA-256 `e6582eb7…e400f`, Signature Scheme v3, cert `CN=SCAI Release 0.5, O=SCAI`. 0.5.1 and 0.5.2 APKs were built later and signed with the same key (they are in `dist/`, which is git-ignored).

## 4. Measurements that are not camera results

| Measurement | Environment | Tag |
|---|---|---|
| Live-view loop E1–E7, pipeline ceilings, per-tool ms | Host JVM + simulated camera | OBSERVED (host). **Not** phone or camera numbers |
| JPEG effect on scopes (q90/75/50) | Synthetic frames | VERIFIED (algorithm property) |
| Phase 1 ≈13,500 req/s | Host simulator | OBSERVED (host) |
| Nagle artefact (F9) | Host simulator | VERIFIED (cause found and fixed in the simulator) |

## 5. Scenario status (TESTING.md and RELEASE.md, updated)

| # | Scenario | Status |
|---|---|---|
| 1 | Remote photo → original saved → in Library | Simulator + Robolectric + emulator. **Not on hardware** |
| 2 | Multi-photo auto transfer, no duplicates/corruption | Simulator (hash/identity dedupe) |
| 3 | Video REC + movie transfer | REC simulator/emulator. Transfer via MTP: JVM only |
| 4 | Live view + tools on a real feed | Synthetic frames + simulator. **No real feed** |
| 5 | Exposure/focus changes reach the camera | Simulator only |
| 6 | Wi-Fi / BLE / USB | PTP/IP + HTTP over loopback/emulator. USB and BLE **untested** |
| 7 | Disconnect/reconnect | Implemented (6-attempt backoff). Not on hardware |
| 8 | UI, glass, animation, accessibility | Robolectric renders. Real GPU blur cost unmeasured |
| 9 | Android versions, makers, screens | Robolectric API 35 layouts + emulator API 29. **No physical devices** |
| 10 | Install, permissions, storage, updates | Emulator. Update from 0.3.0/0.4.0 impossible (keys) |

## 6. Hardware test plan required for verification (CORRECTION_PLAN H1–H12)

| Test | Setup | Pass criteria |
|---|---|---|
| H1 USB connect | FX30 Remote Shooting, USB-C↔USB-C, no adapter, no phone paired | Connected; property table non-empty; capabilities listed |
| H2 Link speed | as H1 | SuperSpeed (1024 B packets); if 512 B, retest with another cable or port |
| H3 Live view | as H1 | fps and frame size recorded; no busy loop; stable for 5 min |
| H4 Capture | as H1, Dest.+Camera | RAW+JPEG saved to Pictures/SCAI; sizes match the card copy |
| H5 Settings | as H1 | ISO, shutter, aperture, WB and focus mode change and read back |
| H6 Record | as H1 | REC start/stop confirmed by the camera |
| H7 Preconditions | phone paired / playback / no card / USB Streaming | Each shows Sony's documented reason |
| H8 Reconnect | unplug/replug; camera off/on | Reconnects; transfers resume |
| H9 Wi-Fi | Access Authen. Off, pairing done | Connects; documents that On is unsupported |
| H10 USB Streaming | USB Streaming | Video shown; app explains that control is unavailable |
| H11 Bluetooth | Bluetooth Rmt Ctrl On | Shutter/record work or are reported as unsupported |
| H12 Lenses | Sony + third-party lens | Controls offered only when the camera reports them |

Plus the live-view evidence capture (roadmap L0):
- A per-camera diagnostics export.
- The Monitor+ black-box comparison ([03 §5](03_LIVE_VIEW_PERFORMANCE_RESEARCH.md#5-third-party-reference-points-observed-unless-tagged)).
