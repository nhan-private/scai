# Phase 17 — Next phase handoff

## 1. State
SCAI 0.6.4-beta (12). Full QA done at software level; three defects fixed (P17-B1…B3); no open Critical/High
software defect. Hardware verification is still zero.

## 2. Release blocker: one FX30 + phone session (about 2 hours)
1. Phase 15 handoff runs 1–16 (USB live view, controls, capture, transfer, MTP, Wi-Fi, recovery).
2. Phase 16 handoff runs 17–22 (Remote API body if available, disconnect during backoff, switch camera, serial
   masked, memory pressure, 30-min soak).
3. Phase 17 additions:
   - 23: Vietnamese UI pass on the phone: every screen, no English sentence left except camera menu names.
   - 24: USB Streaming + a LUT on → open LUT library → the preview shows the reference chart (not a double LUT).
   - 25: Capture while zebra, peaking, false colour, waveform, vectorscope and a LUT are on → file appears in
     Gallery, live view continues.
4. Export diagnostics after each block and send the files.

## 3. Proposed Phase 18 options (not started)
- **A (recommended):** tune from the FX30 exports: live-view pacing, name video codes, phone GPU work if needed.
- **B:** release preparation without hardware: store listing, privacy text, Dependabot, signing-key handover.
