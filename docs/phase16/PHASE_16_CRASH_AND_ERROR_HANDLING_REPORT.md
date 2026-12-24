# Phase 16 — Crash and error handling report

Evidence: CODE, TEST. Crash rates on real devices: **NOT VERIFIED** (no telemetry is sent anywhere by design).

| Failure | Handling | Evidence |
|---|---|---|
| Uncaught exception (any thread) | `installCrashLog` writes `files/last_crash.txt` (private), then hands over to the system handler; Settings → Diagnostics shows it and lets the user clear it | CODE |
| Exception in a background coroutine | `AppGraph` `CoroutineExceptionHandler` logs it; scope is a `SupervisorJob`, so one failure does not cancel siblings | CODE |
| User-facing errors | `ErrorMapper` maps exceptions/PTP codes to categories with plain-language text (EN/VI); `ErrorReporter` shows them | CODE, TEST (Phase 07) |
| PTP "busy"/"not ready" replies | bounded retry with backoff; not reported as success | CODE, TEST (Phase 06/07) |
| Command not applied by camera | read-back verification → `NotAppliedException` → "not applied" message, value reverts to camera value | CODE, TEST (Phase 07) |
| Corrupt / truncated live-view frame | JPEG boundaries checked before decode; failed decode counted (`corrupt`) and skipped, previous frame stays | CODE, TEST (Phase 06) |
| USB transfer error / timeout | session closes → recovery loop | CODE, TEST (sim) |
| Network timeout (Remote API / PTP/IP) | connect/read timeouts on every socket/HTTP call | CODE |
| Oversized network reply | **new:** `IOException("reply too large")` (P16-D4) | TEST `LocalAddressTest` |
| Non-local HTTP target | **new:** `SecurityException`, never sent (P16-D1) | TEST |
| Transfer interrupted | record FAILED with bytes written; partial file deleted; never shown as saved | CODE, TEST (Phase 08) |
| Storage full | pre-check (`TransferManager` free-space check + reserve) and write failure both FAIL the transfer with a reason | CODE, TEST |
| Permission denied | feature-specific message; other features unaffected | CODE |
| Lifecycle (activity recreated, background) | state lives in `AppGraph` (application scope), the foreground service keeps the session; UI re-subscribes to flows | CODE, TEST (Phase 09/13 lifecycle tests) |

**Rule "never silently report success":** reviewed for capture, record, set-property, transfer, delete. Each
reports success only after a camera event/read-back or a verified file. No new violation found in Phase 16.

**Diagnostics privacy:** the export now masks the camera serial (P16-D3). It contains model, firmware,
Android model, timings and the PTP op trace — no images, no Wi-Fi passphrase, no file contents.
