# Phase 06 known issues

Severity scale: Critical / High / Medium / Low.

**No Critical issue is open.**

## Fixed in Phase 06

| ID | Severity | Issue | Fix | Evidence |
|---|---|---|---|---|
| P6-B1 | High | Fixed 250 ms wait after any non-Busy not-ready reply capped live view at exactly 4 fps, whatever the camera produced (F1) | Adaptive scheduler (`0a4bce8`) | L4/L5 4.0 → 28.8 / 14.8 fps [SIM]; T-LV-1/2 |
| P6-B2 | Medium | Fixed 60 ms wait after DeviceBusy halved a 30 fps camera (F2) | Same | L3 16.2 → 28.8 fps [SIM]; T-LV-2 |
| P6-B3 | High | Zero-wait retry after duplicate / no-JPEG replies: busy loop up to 21,409 req/s, 176 % CPU, repeated decodes (F3) | Same; duplicates are no longer decoded | L6/L7 → 65 req/s [SIM]; T-LV-3 |
| P6-B4 | Medium | Each property-changed event caused a full 0x9209 read; an event storm cut live view to 7.4 fps (F4) | Coalescing during live view; 2 s backup poll (D3) | L9 7.4 → 23.2 fps [SIM]; T-LV-4 |
| P6-B5 | Medium | Per-frame receive arrays (≈ 7 MB/s at 30 fps) and a vectorscope that allocated ≈ 2.4 MB per analysed frame (F5, F6) | `FrameBufferPool`; allocation-free vectorscope | 7.2 → 0.1 MB/s; 52 → 0.1 MB/s with tools [SIM]; T-LV-6 |
| P6-B6 | Medium | Scopes delayed publishing of every frame (F6) | Scopes on their own worker | L10 latency p50 12.7 → 9.1 ms [SIM] |
| P6-B7 | Medium | `LiveViewController` never reset its failure counter: 5 interruptions spread over a long session ended live view for good (F7) | Counter resets after a stream delivers ≥ 10 frames | T-LV-9 |
| K-8 | Low | `STALL_MS` comment claimed Sony PTP live view "typically runs ≥ 10 fps" (unverified) | Comment reworded | – |

## Open

| ID | Severity | Issue | Cause | Plan |
|---|---|---|---|---|
| K-HW | High (verification gap, not a code defect) | **Nothing is verified on a physical camera or phone.** All Phase 06 gains are simulator measurements | No hardware reachable from this environment | H1–H3 + H14 on the user's FX30 and phone |
| K-LV | High → **pending verification** | The user's ~4 fps. Phase 06 removes the only mechanism found that produces exactly 4 fps independent of model (P6-B1). Whether that was the cause on the user's bodies is **NOT VERIFIED** | Real reply pattern unknown | One export v2 after 5 min of live view answers it (`loop.reply.*`, `loop.not_ok`, `loop.frame_period_ms`). If fps stays low and the verdict is CAMERA_BOUND or LINK_BOUND, the remaining cause is outside SCAI's scheduling (camera frame production, USB speed, cable) |
| P6-K1 | Medium | Property refreshes from camera events can be delayed up to `max(300 ms, 3 × read time)` during live view; with no events at all, up to the 2 s backup poll. Body-shutter photo detection (ObjectInMemory) can therefore start up to ~2 s later while live view runs | Deliberate trade-off (D3 default) to stop property reads starving live view | User actions (half-press, REC) bypass it. Revisit with hardware event traces; the arbiter (WP3) can give property reads their own lane |
| P6-K2 | Medium | With monitoring tools on, the per-pixel overlay pass (zebra/peaking/false colour, ≈ 9 ms on the host at 960 px) still runs on the frame thread and adds that much latency. On a phone it is likely several times larger [EST] | Overlays must match the picture; the GPU path was not built | GPU (AGSL) display effects (WP10), Phase 07 candidate, phone needed |
| P6-K3 | Low | Scopes can lag the picture by about one frame (they arrive with the next published frame) | Present-before-analyse (design §4 rule 2) | Accepted; counters `scopeRuns/scopeSkips` show it |
| P6-K4 | Low | With a LUT or log conversion on, the displayed image is the processing-resolution copy (e.g. 960 px), not the full decoded frame | Pre-existing behaviour, not changed in Phase 06 | Move the LUT to the GPU path (WP10) so the full frame is converted |
| P6-K5 | Low | The PTP loop still runs on `Dispatchers.IO` inside the session lock; no dedicated `ptp-io` thread or arbiter lanes (WP3) | Not needed by any measurement so far | Implement only if hardware shows lock contention |
| P6-K6 | Low | Remote API live view allocates one `ByteArray` per frame (the stream parser is called without its reusable buffer); no request-loop counters (K-3) | Not on the measured bottleneck path | When the Remote API path is worked on |
| P6-K7 | Low | Benchmark run-to-run noise on the shared host: about ±2 ms latency and ±1 fps | Shared container CPU | Compare trends, not single runs; hardware exports are authoritative |
| K-1 | Medium | `ConnectionPolicy` / `RemoteApiCamera` text still says Remote API bodies are "about 2013–2018" | Carried over from Phase 05 | Info/compatibility text pass (WP7) |
| K-2 | Medium | Classifier thresholds are estimates | No hardware data | Tune from exports |
| K-3 | Medium | Remote API and UVC sessions report no request-loop counters | Carried over | WP6/WP14 |
| K-4 | Low | Registry is a Kotlin table, not the versioned JSON asset; no fixture replay | Carried over | After first exports |
| K-5 | Low | No screenshot test for the compatibility dialog | Carried over | Next UI test pass |
| K-6 | Low | `CameraStatus.liveViewWidth/Height` never set | Carried over (dead fields) | Remove or populate |
| K-7 | Low | Reconnecting USB MTP session reported as `USB_PTP_REMOTE` | Carried over | WP8 |
| K-9 | Low | Lens metadata always `null` | 0x9223 layout unknown (D10) | WP15 after H12 |
| K-10 | – (decision) | Release keystore only in the session scratchpad (D14) | – | User decision |
| K-11 | Low | Pre-existing compiler deprecation warnings | API deprecations | When those files change |

## Regression risks introduced by Phase 06

| Area | Risk | Mitigation |
|---|---|---|
| Live-view request pacing on real bodies | A body with an unusual reply pattern could be paced too slowly or probed too often | Waits are bounded (≤ tcam/2, ≤ 50 ms; idle probe 250 ms; ≤ 200 req/s); every reply class is counted in the export |
| Duplicate detection | Two different frames with identical first/last 256 bytes and length would be treated as a duplicate (not shown until the next frame) | Real sensor noise makes this practically impossible [EST]; keep-alive re-shows a frame every 250 ms anyway |
| Pooled receive buffers | A consumer reading `LiveFrame.jpeg` after `release()` would see the next frame's bytes | Only `MonitorPipeline` releases; it releases after decoding. Ownership tests (exactly-once release, write-after-release throws) |
| Property refresh timing | Settings changed on the camera body show up to ~0.3–2 s later during live view | User-initiated changes read back immediately; P6-K1 |
| Scope worker | A cancelled run could leave a stale hand-over | The new loop drops any pending hand-over before accepting new ones; runs are serialised by a mutex |
