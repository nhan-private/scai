# Phase 16 — Long-session stability report

**All physical long-session measurements (battery, temperature, throttling, hours of live view on a phone
with an FX30) are NOT VERIFIED.** What exists is host-side evidence:

| Scenario | Evidence | Result |
|---|---|---|
| Repeated live-view sessions | Phase 14 `LongSessionSoakTest` (repeated connect → live view → drop cycles against the simulator) | threads, open files and heap return to baseline; every session showed frames |
| Live view + all tools | Phase 09/14 tool-combination benchmarks | no bitmap allocation at steady state |
| Repeated connect/disconnect | Phase 16 `ConnectionRecoveryTest` + Phase 13 cycles | one session at a time, no leaked sessions |
| Repeated error/recovery | Phase 16 bounded-retry test | FAILED after 6 attempts, no endless loop |
| Long transfers | Phase 08 96 MB transfer | byte-exact, +2.6 MB heap |
| Background/foreground | Phase 09/13 lifecycle tests + foreground service | session kept; UI resubscribes |
| Low memory | Phase 16 `MemoryTrimTest` | caches dropped on UI_HIDDEN+ |
| Thermal throttling | Phase 14 `DeviceHealthTracker` records thermal status and battery in the export | instrumentation only, no data |

**Hardware procedure:** use Phase 14 handoff §2 (two 30-minute runs) plus Phase 15 run list. Record from
the diagnostics export: `loop.frames_per_s`, `pipeline.displayed`, heap, thread count, thermal status,
battery %/h, reconnect count and time. Pass criteria to check: no crash, heap growth < 20 MB over 30 min,
thread count stable, reconnect < 10 s after replug.
