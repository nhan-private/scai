# Phase 14 — Thermal, battery and long-session report

**No phone was available. Battery drain, temperature, thermal throttling and long-session behaviour on a
phone are NOT VERIFIED.** What Phase 14 did is make them measurable, and check SCAI's own resource
handling in long simulated sessions.

## 1. New: device health block in the diagnostics export

`core/diag/DeviceHealth.kt` (CODE). While live view runs, `LiveViewController` takes a sample when live
view starts and every 10 s after that; the export takes one more sample and writes this block:

```
--- scai device health v1 ---
schema=1
session.minutes=…            time since live view started
cpu.cores=…
battery.start_percent=…      battery.now_percent=…
battery.charging=…           battery.percent_per_hour=…   (only after ≥ 10 min and not charging)
battery.current_ua=…         raw BatteryManager value; sign and units vary by phone
battery.temp_start_c=…       battery.temp_now_c=…   battery.temp_max_c=…   battery.temp_rise_c=…
thermal.status_now=…         thermal.status_worst=…   thermal.status_name=…   thermal.headroom=… (Android 11+)
app.cpu_percent_of_one_core=…   whole app, averaged over the session (200 = two cores busy)
app.java_heap_mb / app.java_heap_start_mb / app.java_heap_max_mb
app.native_heap_mb / app.native_heap_start_mb
app.threads_start / app.threads_now   app.open_files_start / app.open_files_now
hardware_verified=no
--- end device health ---
```

Design choices:

* Everything is read from Android (sticky battery broadcast, `BatteryManager`, `PowerManager`,
  `Process.getElapsedCpuTime`, `/proc/self`). A value the phone does not give is written `na`, never
  estimated.
* A battery rate over less than 10 minutes is not reported: the phone reports whole percent, so a short
  session would mostly measure rounding.
* Sampling costs one sticky-broadcast read and a few system calls every 10 s (CODE); it is not on the
  frame path.
* A new live-view session (from stopped) starts a new comparison, so one continuous run gives one clean
  block.

Tests: `DeviceHealthTest` (rates from two samples, `na` for missing values, no rate while charging or
for short sessions, reading of a battery broadcast in Robolectric).

## 2. Thermal behaviour

* SCAI does **not** reduce tools, resolution or frame rate when the phone gets hot. That would silently
  change what the user sees, which the brief rules out (decision P14-D8). The thermal state is now in the
  export, so the hardware session can show whether throttling happens and when.
* The CPU reduction of Phase 14 (H1: 140 → 119 % of one core on the host, T1: 68 → 56 %) means less heat
  for the same picture in those configurations (EST; the phone value is NOT VERIFIED).

## 3. Long sessions (SIM, `LongSessionSoakTest`)

25 back-to-back sessions (connect → 0.6 s live view with every tool on → disconnect), one pipeline for
the whole run as in the app:

| Check | Result |
|---|---|
| Threads | 40 → 40 |
| Open files (sockets included) | 271 → 271 |
| Heap after GC, every 5 sessions | 95.9, 96.0, 96.0, 96.0, 96.0, 96.0 MB |
| Analysis buffers | 2 (sized once) |
| Corrupt frames | 0 |

Earlier phases already cover: switching tools every 100 ms while frames flow (no steady-state
allocation, Phase 09); repeated camera dropouts with a fresh retry budget (Phase 06); 96 MB file
transfer with about 2.6 MB of memory growth (Phase 08).

Simulated time is short (about 25 × 1 s). A 30–60 minute phone session is part of the hardware plan.

## 4. Hardware procedure (for the FX30 session)

1. Charge the phone above 80 %, unplug it, close other apps, note the room temperature.
2. Connect the FX30 over USB, start live view with the tools you normally use, keep the screen on.
3. After 30 minutes, export diagnostics (Connect → Info → Export) without stopping live view.
4. Repeat with "everything on" (all tools, scopes, LUT, sharpening) for 30 minutes.
5. From each export read: `battery.percent_per_hour`, `battery.temp_rise_c`, `thermal.status_worst`,
   `app.cpu_percent_of_one_core`, `pipe.presented_fps`, and whether `app.threads_now` and
   `app.open_files_now` stayed near their start values.

Results table (all **NOT VERIFIED** until run):

| Run | %/h | °C rise | worst thermal | app CPU % | fps | threads / files stable |
|---|---|---|---|---|---|---|
| Usual tools, 30 min | — | — | — | — | — | — |
| Everything on, 30 min | — | — | — | — | — | — |
| Monitor+ same setup, 30 min (battery and temperature from Android settings) | — | — | — | n/a | — | n/a |
