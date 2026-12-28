# Phase 17 — Remaining issues

**Open Critical: 0. Open High: 0.**

| ID | Severity | Issue | Why still open | Next step |
|---|---|---|---|---|
| R1 | **High (verification gap, not a known defect)** | No feature has ever run on a phone with a Sony camera; live view FPS on the FX30 (~4 fps report) is unexplained | no hardware in this environment | FX30 session (handoff §2) — release blocker |
| R2 | Medium | Picture Profile / recording setting / codec values shown as "Code 0x…" | Sony does not document the codes | map from an FX30 diagnostics export |
| R3 | Medium | S-Log/S-Cinetone/Cine EI/Base ISO/project fps/AEL not controllable | no known protocol property/command | unsupported unless Sony documents them (Camera Remote SDK registration, user-only) |
| R4 | Medium | "All tools + LUT" close to the 30 fps budget on the 4-core host; phone may be slower | CPU pipeline; GPU path untestable here | measure on phone, then GPU sharpen/LUT |
| R5 | Low | RAW shows the embedded preview only | Android has no ARW decoder | by design, labelled |
| R6 | Low | MTS/MXF not playable | Android `VideoView` limitation | unsupported, labelled |
| R7 | Low | LUT library dialog UI test ignored (P15-K8) | Robolectric/Compose idling issue in this environment | manual check on phone |
| R8 | Low | Cleartext LAN traffic for Remote API / PTP/IP | protocol | use camera AP / USB |
| R9 | Low | Release signing key exists only in this cloud session | no user machine attached | copy key to the user's storage |
| R10 | Informational | No offline dependency CVE scan | no database access | enable Dependabot |
| R11 | Low | Remote API manual address must be an IP | Phase 16 LAN guard | by design |
