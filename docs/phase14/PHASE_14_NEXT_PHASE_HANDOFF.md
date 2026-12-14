# Phase 14 — Next-phase handoff

**Status:** Phase 14 is complete at the software level. **Phase 15 has not been started** and waits for
the user's approval.

## 1. State at the end of Phase 14

* App 0.6.1-beta (versionCode 9), signed with the same certificate as before (updates in place).
* Live view: sharpening with a tone view, LUT or full-width processing no longer reads pixels back from
  a bitmap; with the peaking change, frame time on the host fell 20–27 % in the heavy combinations
  (T1, H1, P9; pixel-identical).
* Focus peaking: branch-free edge test; its host speed no longer depends on the JIT's history
  (9–12 ms → 2–4.5 ms after other code ran in the same JVM; same output).
* Diagnostics export: new device health block (battery, temperature, thermal status, app CPU, memory,
  threads, open files).
* New benchmarks: per-kernel timing, interleaved median pipeline benchmark, 25-session soak test.
* Nothing verified on hardware.

## 2. Hardware session (about 90 minutes; FX30, the phone, and Monitor+ if installed)

Prerequisites: SCAI 0.6.1-beta installed; FX30 USB mode set for PC Remote; phone charged above 80 % and
unplugged; same room temperature for all runs. Export diagnostics after each step
(Connect → Info → Export) and keep the files.

| Step | What to do | What to read in the export | Result |
|---|---|---|---|
| 1 | USB live view, no tools, 5 min | `camera.link`, `loop.frames_per_s`, `loop.reply.*`, `loop.request_p95_us`, `pipe.presented_fps`, `pipe.arrival_to_display_ms` | NOT VERIFIED |
| 2 | Same, usual tools (zebra, peaking, histogram), 5 min | Same + `pipe.analysis_ms` | NOT VERIFIED |
| 3 | Same, S-Log3 view + sharpening, 5 min | `pipe.analysis_ms`, "sharpening last" in the live-view section | NOT VERIFIED |
| 4 | Everything on (all tools, scopes, LUT, sharpening), 30 min, screen on | device health block: `battery.percent_per_hour`, `battery.temp_rise_c`, `thermal.status_worst`, `app.cpu_percent_of_one_core`, threads/files start vs now; `pipe.presented_fps` | NOT VERIFIED |
| 5 | Usual tools, 30 min | Same as step 4 | NOT VERIFIED |
| 6 | Unplug the cable during live view, plug back in, 5 times | Live-view phase log; first-frame time; threads/files in the health block | NOT VERIFIED |
| 7 | Wi-Fi (PTP/IP) live view, usual tools, 5 min | `camera.link=WIFI`, `loop.request_p95_us`, `loop.mean_object_bytes` | NOT VERIFIED |
| 8 | Monitor+ side by side (below) | — | NOT VERIFIED |

### Monitor+ comparison, under equal conditions

Same FX30 settings (record format, picture profile, display), same cable and phone port, same phone
with the same other apps closed, same 5-minute duration, and the same kind of scene (a moving subject or
a slow pan, with lights at the same level).

1. Film both screens with a second phone at 60 fps or more, next to a running stopwatch shown on a
   monitor that the FX30 also sees. Frame counting in that video gives the displayed fps of each app and,
   from the stopwatch, the glass-to-glass delay. This treats both apps the same way and needs no access
   to Monitor+'s internals.
2. Note Monitor+'s own settings (resolution / quality options it offers) and pick SCAI settings that match.
3. Battery and temperature for Monitor+: from Android's battery settings and the start/end battery
   percentage over 30 minutes (steps 4/5 conditions).
4. Record the results in the table below. Do not infer how Monitor+ works from them.

| App | Link | fps (video count) | glass-to-glass ms | dropped / stutter | %/h | °C rise |
|---|---|---|---|---|---|---|
| SCAI | USB | — | — | — | — | — |
| Monitor+ | USB | — | — | — | — | — |
| SCAI | Wi-Fi | — | — | — | — | — |
| Monitor+ | Wi-Fi | — | — | — | — | — |

## 3. Options for Phase 15 (needs the user's choice)

| Option | Content | Needs hardware first? |
|---|---|---|
| **A (recommended after the session)** | Act on the exports: if the camera answers "not ready" or the link is slow, tune for the FX30; if the phone is the limit (`pipe.analysis_ms` near the frame period, thermal status rising), build GPU sharpening and LUT (RuntimeShader, Android 13+, with the CPU path kept for older phones and as a fall-back) and measure it on the phone | Yes |
| B | Release finishing without hardware: keystore hand-over (D14), lint warnings, the Low issues (K-1, K-6, K-7, P8-K5), documentation for users | No |
| C | Camera-control gaps that need code mapping from the export (movie format / record setting / picture profile names, P7-K1) | Yes (export) |

## 4. Things the next phase must not lose

* Measure alone and use interleaved medians (`SCAI_BENCH_REPEATS=5 ./gradlew testDebugUnitTest --tests
  '*MonitoringToolsBenchmark.phase14Report'`); never compare with numbers taken during a full build.
* `Phase14PipelineEquivalenceTest` must keep passing for any change to the display path.
* The device health block and telemetry v2 keys are read by the hardware procedure; keep their names.
* User action still open: the release keystore exists only in this session's scratchpad (D14).
