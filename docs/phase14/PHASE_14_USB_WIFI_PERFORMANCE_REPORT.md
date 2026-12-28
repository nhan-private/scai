# Phase 14 — USB and Wi-Fi performance report

Labels as in the [optimization report](PHASE_14_PERFORMANCE_OPTIMIZATION_REPORT.md). **No USB or Wi-Fi
link to a camera was available: every link measurement on a real camera is NOT VERIFIED.**

## 1. What was measured (HOST-BENCH / SIM)

From the Phase 06 cross-path benchmark, re-run on the Phase 14 code
([`benchmarks/liveview-paths.txt`](benchmarks/liveview-paths.txt)):

| Path | Result | What it means |
|---|---|---|
| USB PTP transport + session, 1024 × 680 frame (119 kB), unlimited link | 0.16–0.17 ms of SCAI CPU per frame (6 010–6 171 fps) | SCAI's USB code is not a bottleneck |
| Same, link model "USB 2.0 high speed at 35 MB/s" (**assumed** bandwidth) | 4.3 ms per 1024 × 680 frame (233 fps ceiling) | A USB 2.0 link alone would allow far more than 30 fps at this size (EST) |
| Same, "Wi-Fi PTP/IP class 5 MB/s / 2 MB/s" (**assumed**) | 24.8 / 60.7 ms per frame (40 / 16 fps ceiling) | On Wi-Fi the link can be the limit; size matters |
| Remote API (Wi-Fi HTTP) stream parser over a real TCP socket | 6 081 fps pushed as fast as possible; follows the camera's pacing | SCAI's parser is not a bottleneck |
| PTP/IP connect + session open, localhost (SIM) | median 6 ms, max 20 ms over 25 sessions | SCAI's start-up work is small; a real camera adds its own time |
| Live view start → first frame shown (SIM) | median 24 ms, max 47 ms | — |
| 25 disconnect / reconnect cycles (SIM) | 0 leaked threads, 0 leaked file descriptors (sockets), every session showed frames | Cleanup after disconnection works in SCAI's code |

The bandwidths above are **inputs**, not measurements of any phone, cable or camera.

## 2. Capability detection is per model

Nothing in Phase 14 assumes one connection mode for all cameras (CODE): the adapter is still chosen from
the USB / network identity and the operations the camera lists (`CameraIdentifier`, `AdapterSelector`,
`SonyCapabilityDetector`), and the request pacing still learns each camera's frame period from its replies
(`PtpPullScheduler`, Phase 06).

## 3. What the FX30 session will measure (already in the export)

| Export key | Meaning |
|---|---|
| `camera.link` | Negotiated USB speed (SuperSpeed vs USB 2.0) or Wi-Fi |
| `loop.request_p50_us`, `loop.request_p95_us` | Time per live-view request (transfer + camera) |
| `loop.mean_object_bytes` | Live-view JPEG size, for the bandwidth this needs |
| `loop.reply.*`, `loop.frame_period_ms` | How often the camera had a new frame / answered busy |
| `loop.lock_wait_share`, `loop.property_read_share` | Time live view waited for other PTP traffic |
| PTP statistics block | Per-operation count, mean, p95, bytes and errors |

Throughput on the phone = `loop.mean_object_bytes × loop.frames_per_s`. Comparing it with the link's
capacity tells whether the link or the camera is the limit.

## 4. Changes in Phase 14

None to the USB, PTP/IP or Remote API code. The measurements give no reason to change them (decision
P14-D9); the open question is the camera's behaviour, which needs the FX30.

## 5. Hardware status

| Item | Status |
|---|---|
| FX30 USB throughput, negotiated speed, request time | **NOT VERIFIED** |
| FX30 Wi-Fi (PTP/IP) throughput, latency, stability | **NOT VERIFIED** |
| Reconnect time after unplugging the cable on a phone | **NOT VERIFIED** |
| Long-session stability on a phone (30 min+) | **NOT VERIFIED** (procedure in the handoff) |
