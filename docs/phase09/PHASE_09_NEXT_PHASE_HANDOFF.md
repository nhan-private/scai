# Phase 09 handoff

## 1. State

- All monitoring tools in the Phase 09 brief exist in code, have unit tests on controlled images, and can run together.
- Nothing has been tested on a real camera or phone. Every hardware result is **NOT VERIFIED**.
- Phase 10 has **not** been started and waits for your approval.
- Open decisions carried forward:
  - Phase 08 Option B (a UI note explaining that live view pauses during a capture transfer) was neither answered nor implemented.
  - The version number (0.5.2-beta, code 7) has not been bumped.

## 2. Hardware test steps (FX30 + your phone, about 30 minutes)

Do these after the Phase 06 live-view procedure (`docs/phase06/PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md`), using the same USB connection.

1. **No tools.** Run live view for 2 minutes with every tool off, then export diagnostics. This is the baseline.
2. **One tool at a time.** Turn on peaking for 1 minute and export. Repeat for zebra, then for the histogram.
3. **Typical set.** Peaking + zebra + histogram + thirds grid for 2 minutes, then export.
4. **Everything.** All tools from the panel, sharpening at 50 % and input S-Log3, for 2 minutes. Export, and note whether the picture stutters.
5. **Accuracy check against the camera.**
   - Set the FX30's own zebra to 95 % and SCAI's zebra to 95 %, and compare the marked areas on a bright subject.
   - They will not match exactly: the camera measures its own signal, while SCAI measures the JPEG live view. Note how far apart they are.
6. **Peaking.**
   - Focus on a textured subject at high ISO (for example 6400) and compare the peaking noise filter on and off.
   - Note whether real edges keep their marks.
7. **Highlight warning.** Point at a window or the sky and check that red appears where the camera shows its own zebra at 100 % or more.
8. **Screen lock.** Lock, then try to tap, pinch, press REC and press Back: none should act. Then long-press to unlock.
9. **Guides.** Try a custom frame (for example 2.20:1), each guide colour, DCI 1.90:1, and the Action/Title labels.

For each export, read these lines:
- `Displayed … fps`, `Decode … ms · analysis … ms · arrival→display … ms`
- `Monitoring tools on: …`
- `Scopes: run … · skipped while busy … · last … ms · sharpening last … ms`

How to judge the results:
- If displayed fps drops by more than about 20 % with the typical set, P9-K1 applies, and the GPU path in §3 becomes the priority.
- If `skipped while busy` is high, the scopes are trailing the picture more often; the picture itself is not affected.

## 3. Proposal: GPU path for display effects (not done; your decision)

**Evidence:**
- [SIM] "everything on" costs about 24 ms per frame on a 4-core computer.
- Display sharpening is the costliest single tool.
- Phone CPU cost is unknown.

**Proposal:** on Android 13+ (API 33), move display-only effects to an AGSL `RuntimeShader` applied with `RenderEffect` at draw time:
- first sharpening;
- then false colour and zebra.

The CPU stays as the fallback, and as the reference the tests compare against.

**Risk:** shader compilation and GPU drivers differ between phones, and none can be tested on this computer. The shader would ship behind a switch, with a fallback to the CPU if it fails to compile.

**Prerequisite:** one hardware session, to show that the CPU path really is too slow on your phone.

## 4. Possible Phase 10 scope (for you to choose)

- Act on the hardware export: the GPU path if it is needed, and tuning of the peaking filter on real noise.
- Named guide presets, which need a small settings schema change.
- The Phase 08 Option B note.
- Any items from your Phase 10 brief.

## 5. Files

Source changes are listed in the [build report](PHASE_09_BUILD_REPORT.md) §3.
