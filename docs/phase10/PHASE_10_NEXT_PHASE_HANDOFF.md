# Phase 10 — Next Phase Handoff

**Status: Phase 10 software work is complete. I am stopping here. Phase 11 has not been started and
waits for your explicit approval.**

## 1. State at the end of Phase 10

| Area | Software status | Hardware status |
|---|---|---|
| Waveform: luma, RGB overlay, RGB parade, R / G / B, scale, position / size / opacity | implemented, tested on exact patterns, rendered | NOT VERIFIED |
| Vectorscope: targets, skin line, 2× zoom, size, opacity | implemented, tested, rendered | NOT VERIFIED |
| Hue / saturation distributions | implemented, tested against exact BT.709 maths, rendered | NOT VERIFIED |
| `.cube` 1D/3D import with strict validation | implemented, 14 invalid-file cases refused | NOT VERIFIED on the phone's file picker |
| LUT library: rename, favourite, category, search, info, preview, delete, persistence | implemented, Robolectric-tested | NOT VERIFIED |
| LUT preview: on/off, intensity, before/after, reset, previous/next | implemented, pipeline-tested | NOT VERIFIED |
| Fixed-point 3D LUT (≤ 65³) | within 1 code of the float path; LUT time in the pipeline 11.6 → 8.2 ms (host) | NOT VERIFIED on a phone |
| GPU processing | not implemented (cannot be tested here) | — |

Commit: see `PHASE_10_BUILD_REPORT.md`. Branch: `claude/admiring-franklin-822ujj`.

## 2. Hardware session for Phase 10 (about 30 minutes, FX30 + phone, USB)

Do these after the Phase 06–09 sessions, or together with the Phase 09 monitoring session. Export
diagnostics after each numbered step. The export now records `LUT last … ms` and a `Colour view:` line.

| Step | What to do | What to record | Answers |
|---|---|---|---|
| H10-1 | Live view, no scopes, no LUT, 2 minutes | export | baseline fps and latency on the phone |
| H10-2 | Turn on waveform (parade), then vectorscope, then hue/saturation; 1 minute each | export after each | scope cost on the phone; "scopes skipped" > 0 means the worker cannot keep up |
| H10-3 | Camera set to S-Log3. Point at a grey card or grey wall. Compare SCAI (input profile Rec.709, no LUT) with the camera's screen, with **Gamma Disp. Assist** on and then off | photo of both screens, waveform reading | **P10-K1:** does FX30 live view carry S-Log3 or a 709 preview? This decides how LUTs must be chosen |
| H10-4 | Lens cap on, then point at a clipped highlight; waveform in **8-bit codes** | the lowest and highest code shown | **P10-K3:** full range (about 0 / 255) or legal range (about 16 / 235) |
| H10-5 | Import a real S-Log3 → Rec.709 LUT (e.g. Sony's official 709 LUT for S-Gamut3.Cine/S-Log3, 33³ or 65³), apply at 100 %, 2 minutes | export (`LUT last` ms, fps), screenshot | LUT cost and fps on the phone; whether the image looks plausible |
| H10-6 | Same LUT + waveform + vectorscope + peaking + zebra, 2 minutes | export | worst common combination (the P8 equivalent) |
| H10-7 | Before / after split, previous/next LUT, reset view, rename / favourite / delete in the library; restart the app | notes | UI behaviour, persistence, original file untouched (check in the Files app) |
| H10-8 | Try to import a non-LUT file (a photo renamed to .cube) | the message shown | error handling on the phone |
| H10-9 | Scope position top-right, size large, opacity 50 %; rotate the phone | screenshots | P10-K8: overlap or covering of the picture or info bar |

Monitor+ comparison (optional): with the same LUT and scopes in Monitor+, note smoothness and whether
its waveform levels match SCAI's on the grey card. Record only what is observable. No claims about
Monitor+ internals.

## 3. Proposals for the next phase (for your decision; none started)

1. **GPU LUT and display path** (only if H10-5/H10-6 show the phone exceeding the frame budget). Upload
   the LUT as a 3D texture and apply it in a fragment shader on the display surface: RuntimeShader on
   Android 13+, or a GLES 3 TextureView path. The CPU path stays as the fallback and the test reference.
   This needs on-device validation. A colour-difference test (GPU vs CPU within 1–2 codes) has to run on
   the phone.
2. **Range and colour-space settings once H10-3/H10-4 are answered.** Add a "Live view range: full /
   legal" option and an explicit "Live view encoding" hint for the FX30 profile, based on the measured
   answer, not on an assumption.
3. **Phase 08 Option B** (still waiting for your answer): a note in the UI while live view pauses during
   capture transfer.
4. **Screenshot coverage.** Keep the Phase 10 Monitor screenshots (tools panel, library) as regression
   images.

## 4. Questions for you

1. Do you approve Phase 10?
2. Do you want Phase 08 Option B implemented?
3. After the hardware session, should the next phase start with the GPU LUT (proposal 1) or with Phase 11
   as you planned it?
