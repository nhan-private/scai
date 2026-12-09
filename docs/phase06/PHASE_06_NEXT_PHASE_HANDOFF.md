# Phase 06 next-phase handoff

**Status: Phase 06 is complete as far as possible without hardware.**
- Phase 07 has **not** been started.
- It waits for explicit approval.

## 1. State at the end of Phase 06

| Area | State |
|---|---|
| Live-view request scheduling (WP1) | Done: adaptive, reply-classified, measured [SIM] |
| Property traffic during live view (WP4-lite) | Done: coalesced, D3 default (events + 2 s backup) |
| Buffers, mailbox, present-before-analyse (WP5) | Done; zero receive/bitmap allocation in steady state [SIM] |
| Recovery (WP9 fix) | Done: retry budget resets after a healthy stream |
| Telemetry | Reply classes, frame period, property-read share, pool counters in export v2; Remote API sessions now report `loop.*` too (`loop.pushed_stream=true`) |
| USB transport (P6-5) | Response merged into a data transfer no longer lost (was a 3 s stall); endless empty reads fail instead of spinning |
| Overlay pass (P6-5) | Split over two threads on ≥ 4-core phones, identical output; still on the CPU |
| Root cause | Identified from source and reproduced in the simulator: [PHASE_06_ROOT_CAUSE_ANALYSIS.md](PHASE_06_ROOT_CAUSE_ANALYSIS.md). On hardware: **NOT VERIFIED** |
| Transaction arbiter / `ptp-io` thread (WP3) | Not done (no measured need) |
| GPU display effects (WP10) | Not done (needs a phone) |
| Hardware verification | **None**: every hardware result is NOT VERIFIED |

## 2. Recommended next step: a hardware session

The most valuable next step is one hardware session with the user's FX30 and phone, before more code. It confirms or refutes the 4 fps root cause and shows the next limit.

**Full step-by-step procedure, field-by-field reading guide and results template:** [PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md](PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md). The summary below is kept for reference.

**H3 Live view (5 min, USB)**
- **Setup:** FX30, USB Connection Mode = Remote Shooting, direct USB-C cable, no phone paired.
- **Steps:**
  1. Open Monitor, tools off, for 5 minutes.
  2. Diagnostics → Export.
  3. Repeat with the usual tools on.
- **Read from the export:**
  - `loop.reply.*`;
  - `loop.frame_period_ms`;
  - `loop.not_ok` codes;
  - `loop.retry_wait_share`;
  - `loop.property_read_share`;
  - `loop.receive_buffers_allocated`;
  - presented fps;
  - verdict.
- **Interpretation:**

  | Export shows | Meaning |
  |---|---|
  | `not_ready` ≫ 0 and fps now well above 4 | P6-B1 was the cause |
  | fps still ≈ 4 and CAMERA_BOUND with `frame_period_ms` ≈ 250 | The body itself produces 4 frames/s over this link (then compare H14) |
  | TRANSFER_BOUND | USB speed or cable: check H2 |

**H1 / H2 (connect, link speed).** Prerequisites for H3; unchanged from Phase 05.

**H14 Monitor+ comparison.**
- **Setup:**
  - Same phone, camera, cable, camera settings and scene.
  - A millisecond clock in view.
  - Screen recorded at 240 fps (or a second phone's slow motion).
- **Steps:** 60 s in each app.
- **Count:**
  - unique frames/s;
  - frame-interval jitter;
  - freezes > 500 ms;
  - glass-to-glass latency (clock on the camera's subject vs clock on the phone screen).
- **Rules:** record both apps the same way. Report only what is observed. Make no claims about Monitor+ internals.

## 3. Candidate Phase 07 scope (for approval)

Pick based on the H3/H14 results:

1. **If H3 is still slow and the verdict points at the transaction lock or property traffic:**
   - WP3, the transaction arbiter with lanes;
   - a dedicated `ptp-io` thread.
2. **If tools-on is slower or laggier than tools-off on the phone:**
   - WP10 GPU display effects: AGSL `RuntimeShader` for zebra, peaking, false colour and LUT on API 33+, with the existing CPU path as fallback.
   - This also fixes P6-K2 and P6-K4.
3. **If H3/H14 look good:** the planned feature work from the Phase 04 roadmap.

Also:
- **K-1:** the "about 2013–2018" text fix.
- **K-3:** UVC counters (the Remote API part was done in P6-5).

## 4. Decisions waiting for the user

| ID | Decision | Default used in Phase 06 |
|---|---|---|
| D3 | Property refresh policy during live view | Events + 2 s backup poll, coalesced (≥ 300 ms) |
| D14 | Release keystore custody (only in the session scratchpad) | Unchanged; at risk if the scratchpad is lost |
| – | Version bump / release of Phase 06 (would be 0.6.0) | Not bumped (0.5.2-beta) |
| – | Approve Phase 07 scope (§3) or a hardware session first (§2) | Waiting |

## 5. Pointers for whoever continues

**Run the benchmark:**
```
./gradlew testDebugUnitTest --tests '*LiveViewEngineBenchmark'
```
- The report is written to `app/build/reports/scai-liveview-engine.txt`.
- Committed outputs are in `docs/phase06/benchmarks/`.

**Simulator knobs** (`SimulatedSonyCamera`):
- `liveNewFrameEveryMs`
- `liveFrameDelayMs`
- `liveEarly` (CODE / DUPLICATE / NO_JPEG)
- `liveNotReadyCode`
- `liveUniqueFrames`
- `propertyDelayMs`
- `propertyEventEveryMs`

**Ownership rule** for pooled frames: only the final consumer calls `LiveFrame.release()`, after it has finished reading `jpeg`.

**Scope worker hand-off:**
- The frame thread may write the hand-over buffer only after winning `scopeBusy`.
- The worker clears `scopeBusy` when done.
- Keep `scopeAnalyzer` confined to the worker and `analyzer` to the frame thread.
