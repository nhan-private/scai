# 01 · Project requirements

Source: the user's own messages (STEP 0–10 and the research/consolidation requests). These are requirements and carry no evidence tag. Where a requirement turned out to conflict with official documentation, the conflict is noted and linked.

## 1. Vision

- **SCAI (Sony Camera All-in-One):** a personal, non-commercial Android app.
- It combines **Monitor+ Pro** (professional monitoring and camera control) with the **Sony Creators' App** (connectivity, remote shooting, media browsing and transfer).
- **The Sony FX30 is the primary development and test camera.**
- The immediate target is an **Android APK**. Future iOS, iPadOS and desktop versions should be kept in mind but **not implemented**.
- The user considers the current UI satisfactory. **It must not be redesigned.**

## 2. Requirements by step (as given)

| Step | Requirement | Delivered (see 06/07) |
|---|---|---|
| 0 Audit | Inspect the repo, architecture, features (complete/broken/mocked/missing), camera comms, build, FX30 limits on Android, duplicates, tests. Do not rewrite, delete working code, add needless dependencies or assume compatibility | [AUDIT_STEP0](../../AUDIT_STEP0.md) |
| 1 Foundation | Fix the architecture without rewriting it | [STEP1_FOUNDATION](../../STEP1_FOUNDATION.md) |
| 2 Connectivity | Priority USB-C > Wi-Fi > Bluetooth. Do not assume Bluetooth carries live view. Pairing, reconnection, state | [CONNECTIVITY](../../CONNECTIVITY.md) |
| 3 Live view | Real camera live view, low latency, stable frames, interruption recovery, portrait/landscape/full screen/orientation. Composition tools: thirds, centre cross, diagonals, square/custom grids, aspect and safe-area guides, focus-area indicators, overlay visibility. Interaction: tap-to-focus and pinch-zoom "where supported". **No placeholder images as live view** | [LIVE_VIEW](../../LIVE_VIEW.md) |
| 4 Photo controls | Exposure (ISO, aperture, shutter, EC, EI, Auto/Manual); focus (AF-S/A/C, DMF, MF, point/area, touch, magnification, MF assist); WB (presets, Custom, Kelvin slider, shift); metering (Multi, CW, Spot, Entire Avg, Highlight); DRO (Off/Auto/Lv1–5); drive (single, continuous, self-timer, exposure/WB/DRO bracketing); P/A/S/M | [PHOTO_CONTROLS](../../PHOTO_CONTROLS.md) |
| 5 Video controls | Video exposure/focus, P/A/S/M movie modes, recording settings (resolution, frame rate, format, codec, bitrate, S&Q, profiles), record start/stop | [VIDEO_CONTROLS](../../VIDEO_CONTROLS.md) |
| 6 Monitoring | 12 tools: histogram, RGB histogram, waveform, vectorscope, false colour, zebra, peaking, LUT preview, LUT management, anamorphic desqueeze, exposure monitoring, magnification. Each tool is an independent module and toggleable. Use real frame data; **no decorative scopes**; document live-view-source limits | [MONITORING](../../MONITORING.md) |
| 7 Remote & media | Photo/video remote, media browser, transfer. **Critical: auto-save originals to Android storage** | [MEDIA](../../MEDIA.md) |
| 8 UI/UX | Apple / Liquid Glass / cinema-monitor / Monitor+ / Creators' App inspired. Dark default. Monitoring screen (live view, status, exposure, focus, REC, quick settings, tools, capture). Panels: ISO, aperture, shutter, EI, WB, focus mode, metering, DRO, drive, shooting mode. No functionality lost for visual effects | [UI_DESIGN](../../UI_DESIGN.md) |
| 9 Integration | Full integration matrix, lifecycle and debugging | [INTEGRATION](../../INTEGRATION.md) |
| 10 Delivery | All tests, static analysis, permissions, startup, connection, live-view stability, memory, crashes; optimisation; signed release APK with correct ID and version; install test; feature lists (implemented / verified / unsupported); known issues; report. **Do not claim production-ready while critical functions are unverified. Do not expose signing credentials** | [RELEASE](../../RELEASE.md) |
| Research (2026-12-01) | Pause features. Research the Sony ecosystem, protocols, models, lenses and Android needs; gap analysis; then validate | `docs/research/*` |
| FPS diagnosis | Explain ~4 fps on FX30. No fake FPS, no blind optimisation, no 25–30 fps promise without evidence | [LIVE_VIEW_FPS_DIAGNOSIS](../LIVE_VIEW_FPS_DIAGNOSIS.md) |
| Multi-model | Low fps on several models: universal vs camera-specific causes | [LIVE_VIEW_MULTI_MODEL_INVESTIGATION](../LIVE_VIEW_MULTI_MODEL_INVESTIGATION.md) |
| Live-view research (2026-12-05) | Compare all Sony live-view routes, Android performance, a Monitor+ benchmark, and options A/B/C | `docs/liveview/*` |
| Consolidation (this package) | Docs only | this directory |

## 3. Standing rules (apply to every future phase)

1. Inspect code before modifying it. Fix bugs related to the step. Fix root causes, not workarounds.
2. Check for regressions. Run tests and Android build checks. Preserve working functionality.
3. Classify bugs as Critical / High / Medium / Low. Document unresolved issues and their causes. **A step is not complete while a Critical bug it introduced or affected remains open.**
4. Do not use mocks to claim that real camera functionality works. Do not create fake camera functionality. Do not invent undocumented camera commands.
5. Do not hide errors or show fake success messages. Do not remove functionality to make tests pass.
6. Do not mark untested hardware features as verified. Do not fake or simulate FPS. Do not promise 25–30 fps without verified support.
7. Do not claim knowledge of Monitor+'s internals beyond public documentation.
8. Do not expose signing credentials.
9. End every step with a report: features, bugs found/fixed, files modified, tests/build, remaining issues. **Do not start the next step without approval.**

## 4. Requirements that evidence has since qualified

| Requirement | Qualification | Tag |
|---|---|---|
| Codec and bitrate as separate settings (STEP 5) | Sony exposes recording format/quality as combined values; there are no separate codec or bitrate properties in the sources read | OBSERVED (libgphoto2 tables) / UNVERIFIED on FX30 |
| Tap-to-focus / pinch-zoom "where supported" | Touch AF over PC Remote exists (0xD2DC) but the coordinate mapping is unverified. Pinch zoom is digital | VERIFIED (code) / UNVERIFIED (camera) |
| Wi-Fi as the second connection choice | On the FX30, Wi-Fi remote with Access Authen. On uses SSH, which SCAI does not implement | OFFICIAL (V6) |
| Smooth live view, Monitor+-like | No documented Sony route gives 25–30 fps over PTP pull. USB Streaming/UVC and HDMI→UVC give video rate **without control** over the same link | OFFICIAL (S3d, S5) / OBSERVED (C6) |
| Focus-area indicators | No focus frames are delivered over PC Remote in SCAI's implementation | VERIFIED (code) |
