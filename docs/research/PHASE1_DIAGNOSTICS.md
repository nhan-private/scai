# Phase 1: read-only diagnostics instrumentation (0.5.1-beta)

Date: 2026-12-01. **No camera behaviour changed.** The live-view loop, capture, polling and
connection logic run exactly as in 0.5.0-beta; Phase 1 only measures and reports.

## What was added

| Where | What it records |
|---|---|
| `ProtocolTrace` / `OpStats` | Per-operation statistics for **every** PTP transaction, including the live-view and property-poll repeats that the trace only counts: count, failures by response code, min/mean/p95/max duration, bytes in (min/mean/max), average interval |
| `LiveViewMetrics` (in `SonyPtpCamera`) | Live-view loop: requests, frames, frames/s, **time waiting for the session lock**, time in the transaction, **non-JPEG replies**, not-OK replies (e.g. `0x2019 DeviceBusy`), exceptions, object bytes, **JPEG width×height** (read from the JPEG header, no decoding) |
| `PtpTransport.linkInfo` | USB: bulk-in max packet size → **SuperSpeed (USB 3.x) = 1024 B, High Speed (USB 2.0) = 512 B**. Wi-Fi: address and "PTP/IP, no authentication" |
| `SonyPtpCamera.diagnostics()` ("camera probe") | DeviceInfo (PTP version, vendor extension id/version/description, functional mode, **all operation, event and property codes**, formats); Sony SDIO protocol version the camera reported (and that the host sent 0xC8); vendor control codes; property-table size; raw values and options of **0xD221 live-view status**, **0xD26A live-view image quality**, 0xD215 images waiting, 0xD222 save destination |
| `AppGraph.liveViewReport()` | Phone side: phase, displayed vs received fps, drop ratio, frame size, decode/analysis time, arrival→display time, pipeline counters, processing width |
| Connect → Info card | Link line, live-view fps/size/decode line, PTP live-view summary line |
| Copy **and** Export | Both now produce the same full report (Export previously omitted the last-crash section) |

## How to read an FX30 report

1. **Link:** `SuperSpeed (USB 3.x)` expected for the FX30's USB-C terminal (Sony spec: SuperSpeed USB
   10 Gbps). `High Speed (USB 2.0)` ⇒ cable, adapter, hub or phone port is limiting.
2. **Camera probe → Sony SDIO protocol** and the **operations** list: tells whether the FX30 accepts
   SCAI's handshake and which opcodes it advertises (input for Phase 4).
3. **Live-view loop:** frames/s; *mean lock wait* (time lost to polls/captures, Phase 5);
   *mean transaction* (camera + link time per frame); non-JPEG and not-OK counts (Phase 2);
   **JPEG size** (answers "how big is PTP live view").
4. **Per-operation statistics → `0x1009(0xFFFFC002)`**: "every N ms" is the request period.
5. **Phone side:** *received* fps far above *displayed* fps ⇒ the phone drops frames (decode/analysis
   bound); both low ⇒ the camera/link is the limit.

## New findings from the instrumentation itself

| # | Finding | Evidence | Consequence |
|---|---|---|---|
| F8 | **The live-view loop has no pacing.** It asks for the next frame as soon as the previous reply arrives | With an instantly answering camera the loop made **≈13,500 requests/s** and the phone displayed ~300 fps with **98 % dropped** (simulator, JVM) | On a camera that answers immediately with a stale frame, SCAI would spin USB and CPU (battery, heat) for no benefit. **Whether the FX30 blocks until a new frame or answers immediately is unknown** — the "every N ms" value in an FX30 report answers it. Fix belongs in Phase 2 (pace to the camera's real frame rate / display rate) |
| F9 | **Earlier simulator live-view performance numbers were artefacts.** The simulator's sockets used Nagle's algorithm, so every data phase waited ~40 ms for a delayed ACK (≈22 fps cap) | Per-operation statistics: all data-in operations ≈42 ms, data-out/no-data ≈0.5 ms; fixed by enabling `TCP_NODELAY` in the **test simulator** (SCAI's own sockets already set it) | STEP 9's simulator frame rates said nothing about SCAI. No app change needed |

## Tests

* `DiagnosticsInstrumentationTest` (4): statistics include summarised repeats and failures by code;
  JPEG size from SOF headers; live-view metrics report; USB speed labels.
* `AppIntegrationTest`: the full report built from the real app graph against the simulated camera
  contains the probe, link, live-view loop, JPEG size (640×360), phone-side section and per-operation
  statistics. A sample report is written to `app/build/reports/scai-diagnostics-sample.txt`.
* Full suite: **252 tests, 251 passed, 1 skipped by design**; lint 0 errors / 51 warnings
  (unchanged). Timing-sensitive suites re-run without failures.
* **Not tested:** this build on the emulator or a phone, and the USB link line (needs a real USB device).

## Build

`dist/SCAI-0.5.1-beta-release.apk` (versionCode 6), signed with the **same key as 0.5.0-beta**, so
it **updates in place** (no uninstall).
