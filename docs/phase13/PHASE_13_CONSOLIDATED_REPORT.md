# Phase 13 — Consolidated report

Phase 13 closed the open questions from Phases 04–12 under the user's authorization. It made
evidence-based decisions, implemented the safe ones, and documented the rest with a verification
plan. Details for each item: [decision log](PHASE_13_AUTONOMOUS_DECISION_LOG.md).
**Nothing was tested on a physical camera or phone.**

## 1. Questions resolved independently (40)

| Area | Resolved |
|---|---|
| Process | Phase approvals (A1), the architecture (A2), the deliverables list (A3) |
| Camera protocol and capabilities | Focus magnifier (B1), 0xD254 (B2), custom WB (B3), AE/AWB lock (B4), Cine EI / gamma (B5), raw codes (B6), new code names (B7), SDIO level (B8), GetObjectInfo sequence (B9), live-view quality (B10), lens source (B11), SSH Wi-Fi (B12), Bluetooth CDM (B13), UVC hub (B14), Sony SDK (B15 → user) |
| Live view and control | Download pause (C1), stale settings note (C2), refresh policy (C3), retry constants (C4), arbiter (C5), GPU path (C6), flaky threshold (C7), S-Log / range (C8), reset-view profile (C9), scope dock (C10) |
| Media and Android | Keep saved history (D-1), RAW orientation (D-2), icons (D-3), date-folder default (D-4), SAF `.part` (D-5), badge query (D-6), format limits (D-7) |
| Release | Version (E1), Gradle modules (E2), keystore (E3 → user), wording (E4), unused fields (E5) |

## 2. Decisions implemented (8)

| # | What the user gets | Evidence level |
|---|---|---|
| B1 | **Camera focus magnifier** (Magnify / Exit / move), shown only when the camera lists its keys | DOC-3P (libgphoto2) + SIM; HW NOT VERIFIED |
| B7 | 21 more Sony codes named in diagnostics. None of them is ever sent: format-card and similar controls are deliberately excluded | DOC-3P + TEST |
| C1 | Note "Live view paused while the photo downloads from the camera" | TEST |
| C2 | Out-of-date settings warning on the monitor | TEST (screenshots EN/VI) |
| D-1 | Clearing the transfer list no longer erases where Library files came from, and no longer breaks duplicate detection (database v2) | TEST incl. migration |
| D-2 | RAW previews turned upright | TEST; HW NOT VERIFIED |
| D-3 | Mirrored icons for right-to-left layouts | Build |
| E1 | Version 0.6.0-beta (8) and release notes | Build |

## 3. Decisions deferred for genuine technical limits (10)

| # | Why it cannot be done safely now |
|---|---|
| B2 | Magnifier absolute setting 0xD254: a 64-bit value format not confirmed on the FX30 |
| B3 | Custom WB capture: codes are known, but no documented sequence |
| B4 | AE/AWB lock: unknown toggle or hold semantics; a stuck lock would silently change exposure |
| B5 | Cine EI, base ISO, gamma, S&Q: no public property codes (only in the gated Sony documents) |
| C1-A | Chunked capture download: the FX30's partial-read support is unknown, and there is a risk of losing a "phone only" capture |
| C5 | PTP arbiter: no measured contention; added threads add race risk |
| C6 | GPU path: shaders cannot be run here, and the phone's CPU cost is unknown |
| C8 | S-Log in live view, full or legal range: only observable on the camera |
| D-5 | Cleaning `.part` files in a user folder: SCAI cannot prove it created them |
| E4/E5 | Low-value text and field clean-ups, kept out of the verified release build |

## 4. Issues that need the user

1. **Hardware session** ([plan](PHASE_13_HARDWARE_VERIFICATION_PLAN.md), 6 sessions). It decides K-LV, P13-K1, P10-K1/K3, the raw-code mapping and the GPU question.
2. **Release keystore (D14):** it exists only in this cloud session's temporary storage. Copy it to your own computer (in a session with your computer attached), or accept a one-time uninstall when a new key is used.
3. **Sony SDK / Command application (D12):** optional; only you can apply.

## 5. Recommended next steps

1. Install 0.6.0-beta and run sessions 1 and 2 of the hardware plan first: live view, control, the magnifier, then capture. Send the exports.
2. Phase 14 option A (evidence-driven tuning) based on those exports. If no hardware is available soon, option B (release hardening) can run without it.
3. Secure the keystore before any further release build.
