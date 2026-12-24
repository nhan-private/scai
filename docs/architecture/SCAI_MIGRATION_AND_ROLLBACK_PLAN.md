# SCAI migration and rollback plan

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). WP numbers: [roadmap](SCAI_FINAL_IMPLEMENTATION_ROADMAP.md). Test IDs: [testing strategy](SCAI_TESTING_STRATEGY.md).

## 1. Strategy

- **Incremental, behind `CameraSession`. No rewrite** (AD1/AD2).
  - Evidence that incremental migration works: every proposed change maps onto an existing seam in the code (the `liveView()` loop, `PtpSession.exclusive`, `pollLoop`/`drainLoop`, `MonitorPipeline.processJpeg`, `CameraDatabase`).
  - Nothing requires touching the UI layer except small additions (WP7 state labels, WP13 tools).
- **Strangler pattern:** each new component is introduced behind a flag next to the old path. The default flips only after the acceptance tests pass (simulator) and, for camera-dependent changes, a hardware export confirms. The old path is removed one release later.
- **Preserve features:** the 256 existing tests are the regression contract, plus new tests per WP. No test may be deleted or weakened to make a change pass.

## 2. Release train

| Release | Contents | Default flags |
|---|---|---|
| 0.6.0-beta | WP0–WP5 | New scheduler, arbiter, event-driven refresh, pools **on**; each with a "legacy" switch in Diagnostics → Advanced |
| 0.6.x | WP6–WP8, WP12, WP13 | as above |
| 0.7.0-beta | WP14 per-camera adaptation, WP10, WP11 after WP9 evidence | Probes off unless verified per profile |
| later | WP15, WP16, (D5) | gated |

## 3. Per-module migration

### M01 Discovery & Identification (WP8)
| Item | Analysis |
|---|---|
| Current | `ConnectionManager` (613 lines): USB/Wi-Fi/BLE discovery, open, attach, reconnect; `ConnectionPolicy` |
| Problems | Identification and adapter choice are embedded in `openUsbSession`, so they are hard to unit-test; Sony preconditions not detected (F6) |
| Proposed | Extract `CameraIdentifier`, `AdapterSelector` (pure functions); `PreconditionChecker` |
| Dependencies | M02, M16 |
| Migration | Move code verbatim into the new functions first (no behaviour change), add tests, then add precondition checks |
| Regression risks | Wrong adapter chosen (PC Remote vs MTP vs Streaming) |
| Verification | Fixture tests over DeviceInfo/descriptors; existing connection tests; H1, H7 |
| Rollback | Revert the extraction commit (pure refactor); precondition checks behind a flag |

### M02 Capability & Profiles (WP7)
| Item | Analysis |
|---|---|
| Current | `SonyCapabilityDetector` (good); `CameraDatabase` Kotlin table with FULL/PARTIAL/CAMERA/PLATFORM states derived from declared connections |
| Problems | No "not yet verified" state; unsourced claims ("~VGA–XGA"; "Live view FULL") (F7, G10, G11) |
| Proposed | `CameraProfile`, JSON `CompatibilityRegistry` with four states and sources, `VerifiedOverride` |
| Dependencies | M03 (raw data), M17 |
| Migration | Generate the JSON from the current table 1:1, set every state to NOT_VERIFIED, then switch `features()` to read the registry. The detector is unchanged |
| Regression risks | Features hidden by mistake (registry must never grant or revoke runtime capabilities except via overrides) |
| Verification | T-CP-1..4; Info screen screenshot tests |
| Rollback | Keep `CameraDatabase.features()` behind a flag for one release |

### M03 Sony Protocol Adapters (WP1, WP4, WP14)
| Item | Analysis |
|---|---|
| Current | `SonyPtpCamera` 717 lines: handshake, properties, capture/drain, movie, live view, loops; `PtpCardSession`; `RemoteApiCamera` |
| Problems | Fixed retries; busy loop; full-table poll during drain (G3b); fixed SDIO 0xC8 (G1/K1); 0x9205 stall risk (K2); one class with many concerns |
| Proposed | Façade + `SonyPropertyService` + `SonyCaptureService` + `PtpReplyClassifier` + `SdioHandshake`; profile-driven deny list |
| Dependencies | M04 arbiter, M02, M14 |
| Migration | 1) WP1 changes only the live-view loop. 2) WP4 moves property/capture code into services **without changing transactions**, verified by trace equality in simulator tests, then changes the refresh trigger. 3) WP14 adds profile-driven behaviour |
| Regression risks | Missed captures (drain timing), stale properties (event-driven refresh), REC confirmation timing |
| Verification | Existing `SonyPtpCameraSimulationTest`, burst/bracket/REC tests; trace-equality tests; T-LV-5; H4–H6 |
| Rollback | Flags: `legacyPropertyPoll` (700 ms full-table poll), `legacyDrainPoll`; WP14 overrides removable per model |

### M04 USB-C Engine (WP3)
| Item | Analysis |
|---|---|
| Current | `UsbPtpTransport` (blocking, 512 KB chunks, interrupt events); `PtpSession.exclusive` = one mutex + `withContext(IO)` |
| Problems | No priority: live view waits behind housekeeping (E4/E5); per-transaction dispatcher hops |
| Proposed | `PtpArbiter` with a dedicated `ptp-io` thread and lanes; `exclusive` → USER lane alias |
| Dependencies | M17 |
| Migration | Introduce the arbiter with a single lane (identical behaviour to the mutex), then enable lanes. Callers migrate lane by lane |
| Regression risks | Deadlock if code inside a transaction block submits another (forbid nested submit, assert in debug); timing changes for capture |
| Verification | T-AR-1..3, T-LV-4; all simulator suites |
| Rollback | Flag `arbiterLanes=false` → single FIFO lane (mutex-equivalent) |

### M05 Wi-Fi Engine (no structural change)
| Item | Analysis |
|---|---|
| Current | `PtpIpTransport` (`tcpNoDelay` set), `RemoteApiClient`, `Ssdp`, join/bind in `ConnectionManager` |
| Problems | Access Authen. (SSH) unsupported (G2); failure not explained clearly |
| Proposed | Typed "authentication required" error (WP8); SSH only via D5 |
| Dependencies | M16 |
| Migration | Error mapping only |
| Regression risks | None expected |
| Verification | Loopback tests; H9 |
| Rollback | Revert the mapping |

### M06 Bluetooth (WP16)
| Item | Analysis |
|---|---|
| Current | `SonyBleRemote` (community-sourced codes, G9) |
| Problems | Unverified on any camera; custom scan needs location ≤ Android 11 |
| Proposed | Keep; evaluate CDM pairing (D11); label NV |
| Dependencies | – |
| Migration | CDM as an alternative pairing entry, not a replacement |
| Regression risks | Pairing flow changes |
| Verification | H11 |
| Rollback | Hide the CDM entry |

### M07 Live View Engine (WP1, WP6)
| Item | Analysis |
|---|---|
| Current | `LiveViewController` (demand, restart, recovery, health); acquisition loop inside each adapter (`SonyPtpCamera.liveView` `:548-589`) |
| Problems | Fixed 250/60 ms waits (E7 → 4.0 fps), busy loop on no-JPEG (F3), unpaced (F8), no per-camera profile |
| Proposed | WP1: `PullScheduler` + `PtpReplyClassifier` in the existing loop. WP6: `LiveViewEngine` + `FrameSource` implementations + `LiveViewProfile`; `CameraSession.liveView()` kept as a wrapper |
| Dependencies | M03, M04, M08, M17 |
| Migration | WP1 edits one function and adds two classes. WP6 moves the loop into `PtpPullSource` with identical behaviour (proved by the same tests) before adding profile learning |
| Regression risks | Over-polling a body that answers "not ready" instantly (bounded by the 200 req/s floor and exponential waits); recovery behaviour change |
| Verification | T-LV-1..3 (WP1), T-LV-1..8 (WP6); `LiveViewHealthTest`, `LiveViewPipelineTest`; H3 |
| Rollback | Flag `legacyLiveViewLoop` restores the fixed-delay loop exactly (kept one release) |

### M08 Reception & Decoding (WP5)
| Item | Analysis |
|---|---|
| Current | New `ByteArraySink` + `toByteArray` per frame; `BitmapFactory` + `inBitmap` ring of 3 |
| Problems | Per-frame allocation/copy; decode bounds every frame; no `inSampleSize` |
| Proposed | `FrameBufferPool`, zero-copy sink, mailbox, SOF-based size detection, conditional `inSampleSize` |
| Dependencies | M07, M17 |
| Migration | Pool behind the existing `runJpeg` API; then mailbox |
| Regression risks | Buffer reuse while still being decoded (ownership bug → corrupt frame) |
| Verification | T-LV-6/7; corrupt-frame counter 0 in stress tests |
| Rollback | Flag `pooledFrames=false` |

### M09 Processing & GPU (WP5, WP10)
| Item | Analysis |
|---|---|
| Current | Serial decode → analyse → publish; CPU only |
| Problems | Tools delay presentation |
| Proposed | Present-before-analyse; analysis worker; AGSL effects on 33+ |
| Dependencies | M08, M12 |
| Migration | Split publish first (same visuals); GPU per effect with CPU parity tests |
| Regression risks | Overlay misalignment by one frame; GPU visual differences; devices with shader bugs |
| Verification | T-LV-8, T-GP-1..2, Roborazzi screenshots |
| Rollback | Flags `presentFirst=false`, `gpuEffects=false` (CPU path kept permanently) |

### M10 Photography Control / M11 Video Control (WP4 indirect)
| Item | Analysis |
|---|---|
| Current | Controllers with read-back; `MovieStateTracker` |
| Problems | None structural; property freshness depends on the refresh trigger (changes in WP4) |
| Proposed | Unchanged APIs; USER lane |
| Migration | None beyond WP3/WP4 |
| Regression risks | Slower read-back if event-driven refresh misses a change (mitigated by the backup poll) |
| Verification | `PhotoControlsTest`, `VideoControllerTest`, UI tests; H5, H6 |
| Rollback | WP4 flags |

### M12 Monitoring (WP13)
| Item | Analysis |
|---|---|
| Current | 12+ tools, guides, rotation/mirror, desqueeze, magnification |
| Problems | No vertical flip, screen lock, reference overlay |
| Proposed | Add three small features using existing settings/panel patterns |
| Migration | Additive; new `MonitorSettings` fields with defaults (settings JSON stays backward compatible) |
| Regression risks | Settings migration; gesture conflicts with the lock |
| Verification | Settings round-trip test; UI tests |
| Rollback | Hide entries |

### M13 Remote Capture (WP4)
| Item | Analysis |
|---|---|
| Current | `capture()`/`drain()`, drain loop, bracket hold, burst ordering fixes |
| Problems | Drain polls the full property table every 120–250 ms (G3b) |
| Proposed | Event + 0xD215-driven drain in HOUSEKEEPING/USER lanes |
| Migration | Behind the `legacyDrainPoll` flag |
| Regression risks | Missed or late RAW+JPEG pairs; bracket cut short |
| Verification | `BurstOrderingTest`, capture simulator tests, H4 |
| Rollback | Flag |

### M14 Media & Storage (WP12)
| Item | Analysis |
|---|---|
| Current | Verified MediaStore/SAF/private writes, SQLite, recovery |
| Problems | Storage-full + "phone only" loses capture; `.part` leftovers; ≥ 4 GB sizes; reinstall listing |
| Proposed | Pre-checks and cleanup; 64-bit sizes |
| Migration | Additive |
| Regression risks | False "storage full" blocks a capture |
| Verification | T-MS-1..4; emulator MediaStore run |
| Rollback | Flags per check |

### M15 Lens (WP15)
| Item | Analysis |
|---|---|
| Current | None |
| Proposed | Display-only `LensInfo` from a verified source |
| Migration | Additive, gated (D10) |
| Regression risks | Wrong lens data shown |
| Verification | Fixtures from real exports; H12 |
| Rollback | Hide |

### M16 Recovery & Errors (WP8)
| Item | Analysis |
|---|---|
| Current | `ScaiError`, `ErrorReporter`, `ConnectionPolicy.diagnose`, reconnect loop, live-view recovery |
| Problems | Different error vocabularies per area; missing preconditions |
| Proposed | One taxonomy; `PreconditionChecker`; live-view states (LV §12) |
| Migration | Map existing errors onto the taxonomy without changing messages first |
| Regression risks | Changed reconnect timing |
| Verification | T-ER-1..2; H7, H8 |
| Rollback | Flag for the checker; taxonomy mapping is internal |

### M17 Diagnostics (WP2)
| Item | Analysis |
|---|---|
| Current | Phase 1 metrics and export |
| Problems | No verdict; not machine-readable |
| Proposed | Classifier + export v2 (keeps v1 text sections) |
| Migration | Additive |
| Regression risks | None for users; export size |
| Verification | T-DG-1..3 |
| Rollback | n/a (read-only) |

## 4. Rollback mechanisms

| Mechanism | Use |
|---|---|
| **Runtime flags** (Settings → Diagnostics → Advanced, persisted; defaults from `BuildConfig`) | `legacyLiveViewLoop`, `arbiterLanes`, `legacyPropertyPoll`, `legacyDrainPoll`, `pooledFrames`, `presentFirst`, `gpuEffects`, `preconditionChecks`, `compatRegistry`. The user can revert a misbehaving change on their own hardware without a new build |
| **Per-model overrides** | Disable a probe or an adaptation for one model/firmware only |
| **Release rollback** | Previous signed APKs in `dist/` (same certificate) install over newer ones only after uninstall or a `versionCode` bump; keep the last good APK |
| **Git** | One WP per commit series on the branch; revertable independently |
| **Data compatibility** | Settings JSON changes are additive with defaults, so older builds ignore unknown keys [REC; verify in WP0]. Transfer DB schema changes are avoided in WP0–WP8. If one becomes necessary, it must be additive and the WP must add an explicit `onDowngrade` path (Android's `SQLiteOpenHelper` refuses downgrades by default), or a downgrade requires reinstalling |
