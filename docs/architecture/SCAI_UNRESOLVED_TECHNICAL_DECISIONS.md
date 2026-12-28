# SCAI unresolved technical decisions

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). Open questions Q1–Q14 and risks K1–K8 come from [package 08](../research/MASTER_RESEARCH_PACKAGE/08_UNRESOLVED_QUESTIONS_AND_RISKS.md). This file lists the **decisions** that depend on them, who decides, and the default if nothing is decided.

## 1. Decisions

| ID | Decision | Options | Evidence needed | Owner | Default until decided |
|---|---|---|---|---|---|
| D1 | Approve this architecture and start Phase 05 with WP1 | approve / change / reject | – | **User** | Nothing is implemented |
| D2 | SDIO host protocol level sent in `GetSdioExtDeviceInfo` (now always 0xC8 = 200) | keep 200 / send the camera-reported level / per-profile | FX30 export (camera-reported level, success at 200), ideally Sony Command reference (K1: PTP 2 may become unusable from 2027 [OFFICIAL S2]) | Claude proposes after WP9; user approves | Keep 200 (works with SCAI's simulators; unknown on hardware) **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| D3 | Property refresh cadence during live view | events only / events + backup poll (2 s proposed) / current 700 ms | Event rate and completeness on real bodies (do all relevant changes raise 0xC203-type events?) [UNVERIFIED] | Claude after WP9 | Events + 2 s backup poll behind a flag; legacy 700 ms available |
| D4 | Use live-view quality 0xD26A | never / user choice / adaptive | Option list and the effect on request time per body (Q3) | after WP9 | Read-only |
| D5 | Support Access Authen. (SSH) Wi-Fi | no / research with official docs / implement | Official handshake documentation (gated S1/S2) and the user's priority; licence check | **User** | No. Explain "turn off + pair" |
| D6 | GetObjectInfo-before-GetObject request sequence (Imaging Edge style [3P C6]) | off / per-profile / always | A/B export per body | after WP9 | Off (probe only) |
| D7 | Minimum API for GPU effects | 33+ (AGSL) / CPU everywhere | Confirm the `RuntimeShader` API level (U6) and phone CPU load data | Claude in WP10 | CPU everywhere until WP10 |
| D8 | HDMI→UVC guided mode scope: Wi-Fi control only, or also a USB hub for PTP control (U4) | Wi-Fi only / hub supported | Hub test on the user's phone | after WP11 test | Wi-Fi control only |
| D9 | Writable Cine EI / log settings | display-only / writable where reported | Property codes and behaviour in an FX30 export (picture profile, base ISO) | after WP9 | Display-only plus existing picture-profile selection |
| D10 | Lens information source | 0x9223 / property codes / EXIF only | Export containing the 0x9223 response and lens-related properties with Sony + third-party lenses (H12) | after H12 | EXIF from saved files only (post-capture) |
| D11 | Bluetooth pairing via Companion Device Manager | keep custom scan / add CDM | H11 result; UX preference | User + Claude | Keep custom scan |
| D12 | Apply to Sony for Camera Remote Command / SDK materials | apply / don't | User's eligibility (Command is corporate-only [OFFICIAL S2]); licence terms for a personal app | **User** | Not applied |
| D13 | Split into Gradle modules (`:core`, `:domain`, `:app`) | now / later / never | Build times, future iOS/desktop work (Kotlin Multiplatform would need `core` free of Android types) | User + Claude | Not now (single module) |
| D14 | Release keystore custody | user keeps a copy / regenerate (breaks in-place updates) | – | **User** | The keystore exists only in the previous session's temporary scratchpad; it is lost when that container is reclaimed |

## 2. Unresolved technical questions that block specific work

| Question | Blocks | Source |
|---|---|---|
| Real cause of ~4 fps on hardware (R1–R6) | Final tuning of WP1 parameters; WP14 | Q1 |
| FX30 live-view frame size, period, reply codes, 0xD221/0xD26A values | Targets; P-B/P-C probes | Q3, Q4 |
| Whether bodies return duplicate frames on GetObject(0xFFFFC002) | `FRAME_DUP` handling relevance | new (LV §7.1) |
| Rate of property-changed events during live view | D3 | new (code review: every event triggers a full 0x9209 read via `refreshSignal`) |
| Phone Camera2 EXTERNAL support; USB 3 link with the user's cable | WP11, H2 | Q6, Q7 |
| BLE codes on FX30 | WP16 | Q8 |
| 0x9223 layout | WP15 | Q9 |
| 0x9205 stall on Creators' bodies | Deny-list content | Q13, K2 |
| ≥ 4 GB movie import | WP12 hardware confirmation | Q14 |
| Monitor+ measured rate on the same setup | Interpreting the gap | Q11 |

## 3. Findings from the Phase 04 code review (new or corrected)

| # | Finding | Effect on earlier documents |
|---|---|---|
| P4-1 | `SonyPtpCamera.pollLoop` refreshes on **either** a property-changed event **or** the poll interval (`withTimeoutOrNull(pollIntervalMs()) { refreshSignal.receive() }`), and every refresh is a full 0x9209 read [CODE `:592-612`, `:640-649`] | Refines G3/E4: contention depends on the camera's event rate as well as the 700 ms poll. Unknown on hardware (D3) |
| P4-2 | PTP/IP sockets already set `tcpNoDelay = true` [CODE `PtpIpTransport.kt:172,201`] | The Nagle issue F9 affected only the simulator. No client change is needed |
| P4-3 | HEIF/HIF/HEIC are already recognised as photos, with HEIF quality labels [CODE `MediaKind`, `SonyProps.kt:236-237`] | Feature D "HEIF where supported" is implemented, not verified |
| P4-4 | Rotation (90° steps) and mirror exist; **vertical flip, screen lock and a reference-image overlay do not** [CODE `MonitorSettings`, `MonitorScreen`] | New WP13 |
| P4-5 | `CameraDatabase.features()` still shows "Remote live view is ~VGA–XGA JPEG" and marks live view **Fully supported** for any declared connection [CODE `CameraDatabase.kt`] | In-app overclaim (F7/G11) → WP7 |
| P4-6 | `CameraDatabase.Support` has no "not yet verified" state | WP7 |
| P4-7 | The live-view collector already decodes on `Dispatchers.Default` with `buffer(1).conflate()` (newest wins), and the bitmap ring already uses `inBitmap` [CODE `MonitorPipeline.kt:117-170`] | Confirms that the pipeline needs splitting (present-before-analyse), not replacement |
| P4-8 | The event loop reads the USB interrupt endpoint / PTP-IP event socket **outside** the session mutex [CODE] | The arbiter design keeps events on their own thread |

## 4. Contradictions still present in original documents (not edited)

See [package 08 §4](../research/MASTER_RESEARCH_PACKAGE/08_UNRESOLVED_QUESTIONS_AND_RISKS.md#4-contradictions-and-outdated-statements-in-the-originals-the-originals-were-not-edited) (X1–X15). Phase 04 adds P4-5 (the in-app text matches the outdated docs). Fixing README/RELEASE_NOTES/KNOWN_LIMITATIONS/TESTING is proposed as part of the 0.6.0 release notes work, if the user approves editing originals.
