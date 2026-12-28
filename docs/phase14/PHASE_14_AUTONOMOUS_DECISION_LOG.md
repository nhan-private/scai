# Phase 14 — Autonomous decision log

Authority: the Phase 14 brief, §9. Priorities applied in order: correctness, stability, low latency,
image quality, resource efficiency, maintainability. Labels as in the
[optimization report](PHASE_14_PERFORMANCE_OPTIMIZATION_REPORT.md).

| ID | Open question | Decision | Reasoning and evidence | Implemented | Verification | Remaining risk |
|---|---|---|---|---|---|---|
| P14-D1 | Phase 13 was not approved in words. Start Phase 14? | Treat the brief as approval, as in Phases 07–13, after checking Phase 13's real status | Phase 13 commits on the branch; final build successful, 480 tests, 0 failed; 8 reports present | Yes (process) | CODE | If the user did not mean to approve Phase 13, Phase 14 builds on unapproved work |
| P14-D2 | Which earlier numbers are a valid baseline? | Measure alone, interleave scenarios, report the median of 5; mark Phase 09–13 monitoring numbers as inflated | Peaking 30.6 ms (Phase 13, measured during the full build) vs 9.1 ms alone; Phase 13 code re-run today matches Phase 14 code | Yes (`phase14Report`) | HOST-BENCH | Host variance remains ±10–30 % per run |
| P14-D3 | Is focus peaking the bottleneck? | Not when measured alone; but its speed was fragile (see D19) | Kernel 2.1–2.3 ms alone; in the pipeline 9.1–9.5 ms including decode and upload | See D19 | HOST-BENCH | ART cost unknown |
| P14-D4 | Rewrite hot loops (sharpen, peaking)? | Rejected | Pixel-identical variants measured slower: sharpen 6.5 → 8.9 ms; peaking early exit 4.7 → 8.0 ms on noise | No | HOST-BENCH | ART may differ; revisit with phone traces |
| P14-D5 | Remove the read-back and the unused write around sharpening? | Yes | Profile: `getPixels` + `setPixels` ahead of decode in H1. After: T1 18.0 → 14.0 ms, H1 28.6 → 22.6 ms; pixel-identical (11 cases) | Yes (`MonitorPipeline`) | HOST-BENCH + TEST | Relies on the shown image having the processing size (asserted by the size check and the tests) |
| P14-D6 | Move sharpening / LUT to the GPU? | Deferred | Largest remaining costs and display-only, but no Android GPU here; brief requires a measured gain | No | — | P9 stays near the limit until done |
| P14-D7 | More threads / more row bands? | No | 4-core host; phones mix core types and a static split waits for the slowest; unmeasurable here | No | EST | Possible latency gain left unused |
| P14-D8 | Reduce work automatically when the phone is hot? | No; export the thermal state instead | Silent tool or quality reduction is forbidden by the brief | Telemetry only | CODE | A hot phone may drop frames; the user sees fps and can switch tools off |
| P14-D9 | Change USB / PTP/IP / Remote API code? | No | 0.16 ms SCAI CPU per USB frame; parser 6 081 fps; no leaks over 25 reconnects | No | HOST-BENCH + SIM | Camera/link behaviour unknown until the FX30 export |
| P14-D10 | How to measure battery and heat without a phone? | Add a device health block to the export (battery, temperature, thermal status/headroom, app CPU, heap, threads, files) | Makes the hardware session self-measuring; read-only Android APIs, no permission needed | Yes (`DeviceHealth.kt`) | TEST (Robolectric) | Phone-specific battery current units/sign; some phones report no thermal status |
| P14-D11 | Sampling interval for device health | 10 s while live view runs, plus one at export | Cheap (sticky broadcast + a few syscalls); fine enough for 30-minute runs | Yes | CODE | — |
| P14-D12 | Battery drain over short sessions | Report a rate only after ≥ 10 min and not charging | Whole-percent resolution makes short rates meaningless | Yes | TEST | — |
| P14-D13 | Keep freeing the bitmap pools when live view stops? | Keep | Frees frame memory when not watching; first frame still in 24 ms median (SIM) | Kept | SIM | 15 bitmap allocations per session start |
| P14-D14 | LUT memo cache for repeated colours | Not done | Exact, but the gain depends on real-frame colour repetition, unknown without hardware | No | — | LUT stays 15 ms single-thread on host |
| P14-D15 | Overlay upload via `copyPixelsFromBuffer` | Not done | Needs premultiplied, byte-order-specific output from every tool: output risk without phone evidence | No | EST | `setPixels` remains about 0.4 ms per layer (host) |
| P14-D16 | Benchmark length inside the normal build | One pass by default; `SCAI_BENCH_REPEATS=5` for report medians | Keeps the full build near its usual length | Yes | — | Single-pass build numbers are noisy; use the report medians |
| P14-D17 | Monitor+ comparison | Documented procedure only | No camera, phone or Monitor+ here; Monitor+ internals are not assumed | No | — | NOT VERIFIED |
| P14-D19 | Peaking took 9–27 ms in a JVM that had run other code first, but 2 ms alone. Fix? | Make the edge test's absolute value branch-free | Only peaking slowed (zebra, luma unchanged), so not CPU load; reproduced without build load; after the change 2.1–4.5 ms in the same condition (3 runs each side); output identical | Yes (`MonitorTools.kt`) | HOST-BENCH + TEST | ART behaviour unknown; the change cannot add work |
| P14-D18 | Version | 0.6.1-beta (9) | Behaviour of the live-view path and the export changed | Yes | Build | — |

## Summary

* Resolved and implemented: D1, D2, D5, D10, D11, D12, D16, D18, D19.
* Resolved by keeping the current code (evidence says no change): D4, D9, D13 (D3 led to D19).
* Deferred because they cannot be measured here: D6, D7, D14, D15, D17.
* Resolved by policy (brief): D8.
