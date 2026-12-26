# 08 · Unresolved questions, risks and contradictions

Detail:
- [RESEARCH_LIMITATIONS_AND_UNVERIFIED_FEATURES](../RESEARCH_LIMITATIONS_AND_UNVERIFIED_FEATURES.md)
- [liveview/TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS](../../liveview/TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS.md)
- [GAP_ANALYSIS §3–5](../SCAI_CURRENT_COMPATIBILITY_GAP_ANALYSIS.md)
- [CORRECTION_PLAN](../CORRECTION_PLAN.md)
- Per-step "Unresolved issues" tables in `docs/*.md`

## 1. Open questions that only hardware can answer

| # | Question | Decides | Evidence needed |
|---|---|---|---|
| Q1 | Why is FX30 live view ~4 fps? Is it R1 (250 ms retry), R2 (GetObjectInfo), R3 (readiness), R4 (lock), R5 (camera period) or R6 (phone)? | All live-view work | FX30 diagnostics export (0.5.1+): request time, reply codes, non-JPEG count, lock wait, link speed |
| Q2 | Does the FX30 accept SDIO 0xC8 (200), or does it need 300? Which opcodes are "PTP 2"? | Handshake, 2027 risk | Export + device info; Sony Command reference **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| Q3 | FX30 live-view frame size, quality options (0xD26A values), 0xD221 values | Profile, targets | Export |
| Q4 | Camera pull rate of Creators'-era bodies (U1) | Absolute targets | Export per body |
| Q5 | 0xD21D movie-state values on the FX30 | REC reliability | Hardware REC test (H6) |
| Q6 | Is the link USB 3 (1024 B packets) with the user's cable and phone? | Link advice | H2 |
| Q7 | Does the user's phone expose Camera2 EXTERNAL (UVC)? Does one USB-C port with a hub allow HDMI capture plus USB control (U4)? | Option C | Phone check; hub test |
| Q8 | Do the BLE codes and filter work on the FX30? | BLE remote | H11 |
| Q9 | What does 0x9223 return for Sony and third-party lenses? | Lens display | H12 |
| Q10 | Is the phone a common factor (all models tested on one phone)? | Root cause | Test a second phone |
| Q11 | Monitor+ fps, jitter and latency on the same setup | Benchmark | Black-box method ([03 §5](03_LIVE_VIEW_PERFORMANCE_RESEARCH.md)) |
| Q12 | Access Authen. default value (V7); the SSH handshake | Wi-Fi PTP-IP | Defaults page; Sony documentation |
| Q13 | Does 0x9205 stall any Creators'-era body as it does the a6300 (K2)? | Settings safety | Per-body evidence |
| Q14 | Do files over 4 GB transfer and verify correctly (u32 `compressedSize`)? | Movie import | MTP test with a long XAVC clip |

## 2. Risks (from the live-view risk register, plus earlier risks)

| # | Risk | Severity | Mitigation proposed |
|---|---|---|---|
| K1 | PTP 2 may become unusable from 2027 (OFFICIAL S2). SCAI handshakes at 200 | High (long-term) | Negotiate the level per camera, based on evidence |
| K2 | 0x9205 stalls some bodies (OBSERVED C6, a6300) | High for affected bodies | Per-model deny list from evidence |
| K3 | Licences forbid reverse engineering (OFFICIAL S1b/S2b) | Legal | No undocumented stream work |
| K4 | Changing the request sequence regresses bodies that work today | Medium | Switchable probe; default unchanged |
| K5 | A refactor regresses capture/transfer | Medium | Changes stay below `CameraSession`; 256 tests; staged |
| K6 | HDMI dongles vary (formats, power, OTG) | Medium | Capability check; honest messages |
| K7 | Wi-Fi PTP-IP on Creators' bodies needs SSH | Medium | Separate project |
| K8 | All benchmarks are host/simulator only | Medium | Targets relative to measured camera rates |
| — | Simulators were written from the same understanding as the client, so they cannot find protocol mismatches | High (verification) | Hardware tests H1–H12 |
| — | No Android Sony SDK; Command is corporate-only | Structural | Ask Sony; stay on documented behaviour |

## 3. Open bugs (not fixed; severity as documented)

| Sev. | Issue | Cause | Source |
|---|---|---|---|
| High (unfixed, research) | Fixed 250/60 ms retries; non-JPEG busy loop; unpaced loop; one lock for everything | Design of `SonyPtpCamera.liveView()` / `PtpSession` | [06 §4](06_EXISTING_CODEBASE_AUDIT.md) |
| Medium | "Phone only" destination + full storage → capture lost | Camera deletes after transfer | MEDIA, RELEASE |
| Medium | Foreground service cannot restart from background on Android 12+ | Platform rule (A7) | INTEGRATION |
| Medium | MTP watch lists all handles every 3 s under the lock when auto-import is on (B8, partial) | `PtpCardSession.watchLoop` | AUDIT_STEP0 |
| Medium | Sony preconditions not detected (F6); unsourced model table (F7) | – | CORRECTION_PLAN |
| Low | No reconnect to the last camera at launch; bracket cut by long NR; duplicate detection only after download; SAF `.part` files not cleaned; English-only transfer notices; portrait tool strip scrolls; Vietnamese long texts; touch-AF mapping; Photo/Video switch is SCAI-side only; glass tint uses frame average; manual input profile; lint warnings | various | RELEASE, UI_DESIGN, MONITORING, CONNECTIVITY |
| Gap | Not seen on a phone or camera: real blur cost, fps with panels open | No device | UI_DESIGN |

## 4. Contradictions and outdated statements in the originals (the originals were not edited)

| # | Where | Says | Current evidence |
|---|---|---|---|
| X1 | [README.md](../../../README.md) | Version 0.5.0-beta; install command names the 0.5.0 APK | 0.5.2-beta is current (APK in `dist/`) |
| X2 | [RELEASE_NOTES.md](../../../RELEASE_NOTES.md) | Latest is 0.5.1 | 0.5.2-beta exists (motion pass, commit `bfe3623`) |
| X3 | [KNOWN_LIMITATIONS.md](../../KNOWN_LIMITATIONS.md) | Titled 0.4.0; "Access Authen. needs SDK"; "~VGA–XGA" | Outdated: SSH (V6); size unsourced (F7) |
| X4 | [CONNECTIVITY.md](../../CONNECTIVITY.md) | "Access Authen. On by default" | Not confirmed (V7) |
| X5 | CONNECTIVITY, COMPATIBILITY, MONITORING | Live view "~VGA–XGA" | No source |
| X6 | [AUDIT_STEP0.md](../../AUDIT_STEP0.md) | Remote API era 2013–2018 | 2013–2016 elsewhere (`CameraDatabase`, liveview docs) |
| X7 | `LiveViewController.kt:69` comment | "Sony PTP live view typically ≥10 fps" | User-observed ~4 fps; third-party a6300 10–15 fps |
| X8 | Lint warning counts | 50 (MONITORING), 51 (RELEASE), 59 (later run) | Different points in time; none are errors |
| X9 | [TESTING.md](../../TESTING.md) | Titled 0.4.0 report | Superseded by RELEASE.md and INTEGRATION.md |
| X10 | Earlier simulator fps numbers | ≈22 fps cap | Nagle artefact (F9) |
| X11 | My earlier reading | "Trace holds per-frame timings" | Wrong (G17); fixed by Phase 1 |
| X12 | [UI_DESIGN.md](../../UI_DESIGN.md) | "Resolution is also in Diagnostics" | Incorrect; corrected in place on 2026-12-01 |
| X13 | FX30 USB Streaming 4K rate | FX30 page: 14.99p/12.5p; another Sony snippet: 30p/25p | FX30 page used |
| X14 | BLE codes | Forks of freemote map the codes differently | All treated as unverified |
| X15 | libgphoto2 `ptp.h` | Tool summary of the unread part contradicted the verbatim part | Unread part not used. 0xFFFFC002/0xD215 were not seen in the verbatim part |

## 5. Sources that could not be read

| Source | Failure |
|---|---|
| developer.sony.com (legacy Remote API) | Refused by the fetch tool: snippets only |
| www.sony.com support (E-mount licensing) | Refused |
| www.sony.net (Creators' App camera list, minimum Android, FX30 support) | DNS failure |
| imagingedge.sony.net, alphauniverse.com, gethypoxic.com | DNS failure |
| pro.sony, sony.eu press | HTTP 403 |
| SDK API reference/README; Camera Remote Command reference | Gated (registration / corporate) |
| developer.android.com external-camera page | 404 (AOSP A9 was read instead) |
| libgphoto2 `config.c` | HTTP 429 |
| Creators' App PDF | Binary |
| monitorplus.cc, Google Play, App Store (Monitor+) | DNS failure: snippets only |
| FX30 HDMI output page; FX30 defaults page (TP1000888857); FX30 firmware page | Not read |
| Licence agreements S1b/S2b; `ptp.h` | Partially verbatim (~40 k characters); the rest was a model summary, not relied on |
