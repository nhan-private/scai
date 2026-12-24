# Implementation roadmap (needs approval; nothing started)

Labels/sources: [README.md](README.md). Each phase ends with tests, an Android build, a regression check,
and a report; a phase is not complete while a Critical bug it introduced or touched remains open. No phase
changes the UI design.

| Phase | Content | Files | Gate to start | Acceptance (simulator unless stated) | Hardware check |
|---|---|---|---|---|---|
| **L0. Evidence** | Per-camera diagnostics exports + Monitor+ black-box comparison (targets doc §3) | none (you) | – | – | Yes: the data |
| **L1. PTP loop fixes** (Architecture A) | E1 adaptive scheduler + reply classification; E2 GetObjectInfo/readiness **as a switchable probe**, default unchanged until data supports it; E3 session arbiter (live view first, event-driven refresh); remove busy loop | `SonyPtpCamera`, `PtpSession` | your approval (L0 desirable, not required: the fixes are protocol-neutral) | E7 scenarios: 30 fps camera with Busy/other code → ≥ 27 fps; contention scenarios ≤ 5 % loss; requests/frame ≤ 1.5; all existing capture/transfer/property tests pass | FX30 + one other body: received fps vs before |
| **L2. Pipeline** | E5 pooled buffers; E7 decoupled analysis; E9 vsync presentation; E6 `inSampleSize` for oversized frames | `MonitorPipeline`, `ByteArraySink`, `LiveviewStreamParser`, `LiveViewController` | L1 done | all-tools display rate ≥ default rate on simulator; zero hot-path allocations > 1 KB; existing pipeline tests pass | phone frame times |
| **L3. Engine & profile** (Architecture B) | `LiveViewSource` interface beneath `CameraSession.liveView()`; `LiveViewProfile`; E11 limiting-stage classifier in Diagnostics/export | new `core/live/*`, `CameraSession`, sessions | L1–L2 | classifier names the injected bottleneck in each simulator scenario | per-model exports show correct class |
| **L4. Per-camera adaptation** | Use 0xD221/0xD26A, GetObjectInfo order, Remote API size, poll cadence per profile; verified-overrides table | profile, `SonyPtpCamera`, `RemoteApiCamera` | L0 data for ≥ 2 bodies | no change for bodies without data | each adapted body improves or stays equal |
| **L5. UVC / HDMI option** (Architecture C) | Harden `ExternalVideoSource`; phone capability check; guided "HDMI capture + Wi-Fi control" mode reusing existing screens; SurfaceView only if frame-time data shows need (E10) | `core/uvc/*`, connection flow | L3 | simulator N/A; unit tests for capability reporting | capture dongle on ≥ 1 phone |
| **L6. GPU tools** | AGSL shaders for LUT/false colour/zebra/peaking on API 33+; CPU path stays for minSdk 29 | `core/analysis`, `MonitorScreen` draw | L2 | visual parity tests (Roborazzi) CPU vs GPU | phone CPU load |
| **R1. Research track** | Monitoring push stream: only with official documentation (Camera Remote Command access) | – | documentation available | – | – |

Order of value: **L1 > L2 > L3 > L5 > L4 > L6.** L1 alone addresses every SCAI-side mechanism measured so far.
