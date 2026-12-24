# Phase 15 — Autonomous decision log

Decisions taken under the Phase 15 authorization. "Verification" names the strongest evidence
available; nothing below is hardware-verified.

| # | Question | Decision | Reasoning and evidence | Implemented | Verification | Risk |
|---|---|---|---|---|---|---|
| D15-1 | Start without an explicit Phase 14 approval? | Treat the Phase 15 brief as approval, as in Phases 07–14, after checking Phase 14 is complete | Commits, successful build and 11 reports present | Yes | Checked in git | The user may have wanted changes to Phase 14 first |
| D15-2 | How to test cameras with no hardware? | Software-level only; every physical result NOT VERIFIED; write reusable procedures and an evidence importer | Brief: "continue all possible work without pretending" | Yes | — | None |
| D15-3 | What does SOFTWARE VERIFIED apply to? | Protocol paths and features of SCAI, never camera models | A simulator shows how SCAI talks, not how a body answers; a model row can be at best DOCUMENTED SUPPORT without hardware | Yes (`EvidenceClassifier`; test asserts no model gets it) | TEST | Readers may expect "software verified" per model; the matrix explains it |
| D15-4 | Is a Sony-documented "not available" row UNSUPPORTED or NOT VERIFIED? | UNSUPPORTED | Sony's own menus/docs omit the connection, or the protocol cannot carry it (e.g. audio over PTP, authenticated Wi-Fi without the SDK) | Yes | DOC | A firmware update could add a feature; the matrix lists the source |
| D15-5 | Model identification by prefix (P15-D1) | Exact code first; otherwise the **longest** code followed by a separator; otherwise the marketing name | Old rule read `ILCE-7M5` (α7 V, shipping since late 2025) as the 2013 α7 | Yes | TEST (`CameraIdentificationTest`) | An unexpected suffix without a separator now shows as unknown (safe: rows become NOT VERIFIED, capabilities unchanged) |
| D15-6 | Add the α7 V? | Yes, Creators generation with USB PC Remote, MTP, USB Streaming, Wi-Fi PTP/IP, Bluetooth, HDMI | Sony Help Guide ILCE-7M5 (helpguide.sony.net/ilc/2540, fetched 2026-12-15): "USB Cnct Mode" lists Live Stream (USB Streaming), MSC, MTP, Remote Shoot/Trn.; "Remote Shoot Function"; "Access Authen. Settings"; "Bluetooth Rmt Ctrl"; "HDMI Output" | Yes | DOC-SONY | Wi-Fi PTP/IP without authentication is inferred from the same menu structure as other Creators bodies; not tested |
| D15-7 | Add other recent or rumoured models? | No | Only models with a fetched Sony document are added | — | — | Users of other new bodies see "unknown" (safe) |
| D15-8 | FX6 model string | Keep `ILME-FX6V`; do not add aliases | No document gives the string the FX6 reports over USB | No | NOT VERIFIED | An FX6 reporting "ILME-FX6" shows as unknown (only MTP card import is relevant for it) |
| D15-9 | How should user exports enter the matrix? | A parser (`HardwareEvidence.parse`) reads the export; a person adds `HardwareResult` rows with the file name | Outcomes such as "the ISO changed on the body" are not in the export; automating them would fabricate verification | Yes | TEST | Manual step; documented in the hardware testing report §5 |
| D15-10 | Objective live-view rule for the importer | ≥ 20 frames displayed, 0 corrupt, presented fps > 0 | Same minimum as the limiting-stage classifier | Yes | TEST | Short sessions are rejected |
| D15-11 | Make the simulator's identity configurable | Model, firmware and serial parameters (defaults unchanged) | Needed for multi-generation personas; old tests unaffected | Yes | TEST | None |
| D15-12 | Generate the matrix or write it by hand? | Generate from `CameraDatabase` + `EvidenceClassifier` in a test (`build/phase15/compatibility-matrix.md`) | Keeps the document identical to what the app shows | Yes | TEST | — |
| D15-13 | Add latency percentiles to the export now? | No; record as P15-K3 and use a slow-motion video method in the procedure | The pipeline keeps only the last frame's latency; adding a percentile tracker touches the live-view hot path, which Phase 14 just tuned; not needed until a hardware session exists | No | — | Hardware session must use the video method |
| D15-14 | Lens metadata decoding (D10) | Keep disabled | No public description of Sony's lens property layout; decoding guesses would be fabricated data | No | — | Lens info only from saved EXIF |
| D15-15 | Version | 0.6.2-beta (versionCode 10) | Identification behaviour changed | Yes | Build | — |
| D15-16 | Send test commands to "probe" a body's support? | No | Brief forbids arbitrary commands; no hardware anyway | — | — | — |
