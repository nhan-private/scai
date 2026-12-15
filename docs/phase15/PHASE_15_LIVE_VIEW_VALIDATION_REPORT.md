# Phase 15 — Live view validation report

**Physical live view validation: NOT VERIFIED for every camera.** No camera or phone was available.
This report states what is known, how each number was measured, and what the hardware session
must record.

## 1. Per-camera record (required fields)

| Field | FX30 | FX3 | FX6 | α1 / α1 II | α7 III / IV / V | α9 / II / III | α6xxx | Remote API bodies |
|---|---|---|---|---|---|---|---|---|
| Firmware | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Android device / OS | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Connection | USB PC Remote (DOC) | USB PC Remote (DOC) | No remote live view (DOC: MTP + HDMI only) | USB PC Remote (DOC) | USB PC Remote (DOC) | USB PC Remote (DOC) | USB PC Remote (DOC; α5100/α5000: Wi-Fi only) | Wi-Fi Remote API (DOC) |
| USB negotiated speed | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | n/a |
| Output resolution | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Received / decoded / displayed fps | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Latency avg / percentile | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Dropped frames | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| CPU / GPU / RAM | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Stability over time | NOT VERIFIED | NOT VERIFIED | — | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |

The user's earlier report of about 4 fps on the FX30 and other Sony bodies remains the only
real-hardware observation. It was not measured by a SCAI export and its cause is still open (K-LV).

## 2. What each live-view number in an export means

| Export key | Measured where | Meaning | Not |
|---|---|---|---|
| `loop.frames_per_s` | Phone, PTP request loop | New JPEG frames obtained from the camera per second ("received from camera") | The camera's sensor or encoder rate |
| `loop.request_p50_us` / `p95_us` | Phone | Time per live-view transaction (request → reply) | Camera processing alone (link and phone included) |
| `loop.reply.not_ready`, `loop.empty_reply_share` | Phone | Replies with no new frame | — |
| `pipe.received_fps` | Phone, after the transport | Frames handed to the decoder per second | — |
| `pipe.presented_fps` | Phone, after decode | Frames shown per second ("displayed") | Screen refresh |
| `pipe.drop_ratio` | Phone | Share of received frames replaced by a newer one before display (latest-frame-wins) | Lost USB packets |
| `pipe.decode_ms` | Phone | JPEG decode time per frame | — |
| `pipe.arrival_to_display_ms` | Phone | Arrival → shown, last frame only | A percentile; glass-to-glass latency |
| `loop.frame_size` | Phone | Size of the live-view JPEG | Recording resolution |
| `verdict` | Phone, rule-based | The stage that most likely limits fps (camera, transfer, retry, lock, decode, display) | Proof; an inference from fixed thresholds |
| device health block | Phone | CPU % of one core, heap, threads, files, battery, thermal status | GPU utilisation (Android exposes none to apps) |

"Decoded fps" is not exported separately: every received frame that is not superseded is decoded,
so decoded ≈ presented, and `pipe.drop_ratio` shows the difference from received.

**Gap P15-K3:** the export has only the last frame's arrival → display time, no average or
percentiles. The hardware procedure therefore measures glass-to-glass latency with a slow-motion
phone video of a stopwatch (handoff §2.1). Adding p50/p95 to the export is proposed for the next phase.

## 3. Attributing a low frame rate

| If the export shows | The limit is most likely | Evidence rule |
|---|---|---|
| `loop.empty_reply_share` ≥ 0.5 or many `not_ready` replies, request times short | Camera output (it had no new frame) | `CAMERA_BOUND` |
| Request p95 high, `transaction_share` ≥ 0.7 | Protocol / transport (USB or Wi-Fi), not separable from camera response | `TRANSFER_BOUND` |
| `retry_wait_share` ≥ 0.3 | SCAI's back-off after failed requests | `RETRY_BOUND` |
| `lock_wait_share` ≥ 0.3 | Other camera transactions (property reads) holding the session | `LOCK_BOUND` |
| received ≫ presented, decode time × fps ≥ 0.8 s/s | Decoding on the phone | `DECODE_BOUND` |
| received ≫ presented, decode cheap | Rendering / main thread | `DISPLAY_BOUND` |
| `thermal.status_worst` ≥ 2 and fps falling over time | Phone throttling | Device health block |

## 4. Software-level results (SIM / HOST-BENCH, not hardware)

Phase 15 re-ran SCAI's simulator live-view tests; these show that the code path works and
recovers, not what any camera achieves.

| Check | Result | Level |
|---|---|---|
| Live view frames arrive for Creators-era, PC-Remote-era and unknown-model personas | 3–5 frames each, within 10 s timeout | SIM |
| Live view ends (does not hang) when the link drops; a fresh session gets frames again | Pass | SIM |
| Reconnect returns the same capabilities read from the camera | Pass | SIM |
| Phase 14 live-view engine and pipeline benchmarks | See `PHASE_15_AUTOMATED_TEST_REPORT.md` §3 | HOST-BENCH |

No FPS figure in this report describes a Sony camera.
