# Phase 14 — Live view benchmarks

All numbers on this page are **HOST-BENCH** or **SIM** (see the labels in the
[optimization report](PHASE_14_PERFORMANCE_OPTIMIZATION_REPORT.md)). **No camera or phone was measured.
Every hardware column is NOT VERIFIED.**

## 1. The stages the brief asks for, and where each can be measured

| Quantity | Host / simulator (this phase) | On the FX30 + phone |
|---|---|---|
| Source FPS (camera) | Not observable: the camera decides. The simulator's rate is an input | Not directly observable over PTP; `loop.frames_per_s` with `loop.reply.*` shows how often the camera had a new frame |
| Received FPS | `received` in the engine benchmark (below) | `pipe.received_fps` in the export |
| Decoded / displayed FPS | `displayed` (every decoded frame is published; drops happen before decode, in the mailbox) | `pipe.presented_fps`, `pipe.drop_ratio` |
| Dropped frames, queue length | Mailbox drops; the queue is one slot by design (latest frame wins) | `pipe.drop_ratio`, mailbox drops in the export |
| Latency | Arrival → display p50 / p95 | `pipe.arrival_to_display_ms` (phone side only; the camera's own delay is not visible) |
| Frame intervals | `loop.frame_period_ms` (SIM) | Same key in the export |

## 2. Live view engine (SIM, Phase 06 benchmark, re-run)

The host is slower today than when the Phase 13 file was recorded. To separate that from Phase 14's
change, the benchmark was run on the **Phase 13 code today** and on the **Phase 14 code today**:

| Scenario | Phase 13 file (earlier day) | Phase 13 code, today | Phase 14 code, today |
|---|---|---|---|
| L1 instant camera, no tools — displayed | 175.0 fps, p95 3.8 ms | 165.2 fps, p95 6.6 ms | 166.0 fps, p95 6.6 ms |
| L10 33 ms camera, tools + scopes — latency p50 / p95 | 7.9 / 9.6 ms | 10.0 / 14.2 ms | 10.3 / 13.1 ms |
| L11 instant camera, tools + scopes — displayed | 160.1 fps | 102.8 fps | 103.0 fps |

Phase 13 code and Phase 14 code give the same result on the same day: **no regression**. (L10/L11 use
zebra + false colour + all scopes, without sharpening or a tone view, so Phase 14's change does not run
there — CODE.) Raw: [`benchmarks/engine-phase13-code-today.txt`](benchmarks/engine-phase13-code-today.txt),
[`benchmarks/engine-phase14-code.txt`](benchmarks/engine-phase14-code.txt).

L2–L9 (camera pacing, busy and error replies, dropouts) are unchanged within 1 fps; see the raw files.

## 3. Monitoring pipeline before / after (HOST-BENCH, median of 5 interleaved runs)

Source 1024 × 680 JPEG, paced at 33 ms (30 fps) and unpaced ("max").

| Scenario | fps | latency p50 / p95 before | after | proc before → after | max fps before → after |
|---|---|---|---|---|---|
| B0 no tools | 30.0 | 3.2 / 4.6 | 3.6 / 5.3 | 3.1 → 3.4 | 322 → 323 |
| S2 peaking | 30.0 | 9.7 / 12.6 | 9.4 / 13.0 | 9.5 → 9.4 | 101 → 84 |
| S12 sharpening | 30.0 | 11.3 / 13.8 | 10.8 / 14.4 | 11.0 → 10.8 | 86 → 82 |
| T1 S-Log3 + sharpening | 30.0 | 17.4 / 22.1 | **13.9 / 18.7** | **18.0 → 14.0** | **52.5 → 70.3** |
| T2 LUT + sharpening | 29.7 → 30.0 | 26.6 / 36.7 | 23.3 / 31.3 | 26.3 → 22.6 | 34.4 → 42.5 |
| T3 peaking + zebra + sharpening | 30.0 | 17.5 / 22.2 | 16.7 / 21.9 | 17.3 → 16.3 | 54.5 → 58.9 |
| H1 everything | 29.7 → 30.0 | 30.1 / 61.3 | **22.1 / 28.3** | **28.6 → 22.6** | 35.0 → 40.0 |
| P9 everything + LUT | 28.3 → 29.0 | 47.0 / 65.9 | 43.6 / 66.1 | 35.4 → 33.1 | 25.0 → 30.0 |

Final code (sharpening fix + branch-free peaking), measured after the final build, median of 5
([raw](benchmarks/pipeline-final-median5.txt)):

| Scenario | fps | latency p50 / p95 | proc | max fps |
|---|---|---|---|---|
| B0 no tools | 30.0 | 3.3 / 4.9 | 3.3 | 345 |
| S2 peaking | 30.0 | 9.7 / 13.0 | 9.6 | 96 |
| S12 sharpening | 30.0 | 9.8 / 13.1 | 10.0 | 90 |
| T1 S-Log3 + sharpening | 30.0 | 12.8 / 17.8 | 13.2 | 69 |
| T2 LUT + sharpening | 30.0 | 23.7 / 33.9 | 24.0 | 50 |
| T3 peaking + zebra + sharpening | 30.0 | 16.0 / 20.1 | 16.3 | 59 |
| H1 everything | 30.0 | 20.7 / 25.5 | 20.9 | 44 |
| P9 everything + LUT | 30.0 | 28.0 / 36.9 | 28.2 | 32 |

Differences under about 10 % are inside the run-to-run spread on this host (B0, S2, S12, T3, P9 —
the change does not run in B0, S2 and S12 at all). The single-run Phase 09 table measured alone today
is in [`benchmarks/monitoring-tools-phase09-scenarios-isolated.txt`](benchmarks/monitoring-tools-phase09-scenarios-isolated.txt).

## 4. Start-up and recovery (SIM, `LongSessionSoakTest`)

25 sessions, each connect → live view with every tool on → disconnect, simulator at 30 fps:

| Measure | Result |
|---|---|
| Connect + PTP/IP session open | median 6 ms, max 20 ms (localhost; a real link adds its own time) |
| Live view start → first frame shown | median 24 ms, max 47 ms |
| Frames shown in the 0.6 s after the first frame | 14–17 per session (source 18), 0 corrupt |
| Threads / open files / heap after 25 sessions | 40 → 40 / 271 → 271 / 95.9 → 96.0 MB |

Raw: [`benchmarks/soak-25-sessions.txt`](benchmarks/soak-25-sessions.txt).

## 5. Hardware results

| Measurement | Status |
|---|---|
| FX30 over USB, Wi-Fi: received / displayed fps, latency, drops | **NOT VERIFIED** |
| Phone CPU, GPU, temperature, battery during live view | **NOT VERIFIED** (now exported, see the thermal/battery report) |
| Monitor+ side by side | **NOT VERIFIED** (no hardware; procedure in the handoff) |
