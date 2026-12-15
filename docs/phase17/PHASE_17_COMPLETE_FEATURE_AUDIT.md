# Phase 17 — Complete feature audit

Method: for each module, the implementation was read in source (not taken from earlier reports), mapped to its
tests, and checked for the brief's risk classes (crash, ANR, stale state, misleading success, unsupported commands,
duplicates, leaks, threading). Status per feature: `PHASE_17_RELEASE_READINESS_MATRIX.md`. 87 main source files,
100 test files after Phase 17.

| Module (main code) | What was checked in source | Result |
|---|---|---|
| Connectivity (`core/connection`, `core/ptp`, `core/remoteapi`, `core/ble`) | one session under a mutex; bounded retries; user-intent epoch (Phase 16); USB detach → no reconnect loop; LAN-only HTTP; `!!` uses (all guarded) | no new defect |
| Identification / capability (`core/compat`, `core/sony`) | prefix matching (fixed in Phase 15); controls exposed only when the camera lists them | no new defect |
| Live view (`core/live`, `domain/LiveViewController`) | latest-frame-wins mailbox; no main-thread decode (asserted in tests); buffers pooled; release stops traffic | no new defect |
| Photo/video controls (`domain/CameraControlsController`, `VideoController`, `ShootingController`) | set → read-back verify; "not applied" shown; record state from camera property only; connection loss while recording reported, not hidden | no new defect |
| Monitoring + scopes (`core/analysis`, `MonitorPipeline`) | tools never mutate the camera picture; signal vs displayed source; LUT replaces log view (single transform) | **P17-B3** found: LUT library preview could stack a LUT on a converted UVC frame → fixed |
| LUT (`LutStore`, `Lut`) | validation, size limits, metadata separate from file, file never rewritten | no new defect |
| Transfer + storage (`core/transfer`) | byte count + signature + SHA-256 duplicates; `.part`/pending publish; FAILED on cut link (new test) | no new defect |
| Library (`core/media`, `LibraryScreen`) | lazy thumbnails, bounded caches, delete confirmations, camera vs phone distinction | no new defect |
| Android integration (manifest, `ScaiApplication`, service) | exported components, backup rules, memory trim, crash log | **P17-B2** (= P16-K5): device-to-device transfer not excluded → fixed |
| UI text (`ui/`) | every `t("…")` literal vs the Vietnamese table | **P17-B1**: 12 strings untranslated → fixed + test; "Live view"/"Live View" inconsistency → unified |

## Grep-based sweeps
| Sweep | Finding |
|---|---|
| `runBlocking` / `GlobalScope` in main code | none (ANR risk class absent) |
| `Thread.sleep` in main code | 2, both on background I/O threads (PTP busy back-off, USB event poll) |
| `!!` (18 uses) | each guarded by a prior null check or set immediately before use |
| HTTP clients | only `RemoteApiClient` and `Ssdp`, both LAN-guarded |
| Success messages | capture/record/set/transfer/delete report success only after camera confirmation or verified file (re-checked) |
