# Phase 11 known issues

Severity: Critical / High / Medium / Low. **No Critical or High issue is open.** Hardware status for everything: NOT VERIFIED.

| ID | Severity | Issue | Impact | Proposed handling |
|---|---|---|---|---|
| P11-K1 | Medium | Cine EI, Cine EI Quick, base ISO, project frame rate, S&Q frame rate and gamma (S-Log2/3, S-Cinetone, HLG) cannot be read or set: no PTP property codes are known | These FX30 cinema features must be set on the camera body | Map codes from FX30 diagnostics exports (cinema matrix §3). No guessed codes |
| P11-K2 | Medium | Picture profile, record setting and file format values show as "Code 0x…" | You can choose a slot or setting but can't see its name in SCAI. Presets restore the same code on the same body | Same mapping session |
| P11-K3 | Medium | Exposure lock is not available | No AEL button | Needs a documented command; only the indication property is known |
| P11-K4 | Low | Preset values are camera-specific keys | A preset from another model may apply only partly (shown clearly as skipped) | By design. The plan warns when the model differs |
| P11-K5 | Low | A preset is applied one value at a time, each waiting for camera confirmation (up to 2 s per value) | A large preset with several changes can take a few seconds | By design: confirming each value is what makes the result trustworthy. "Applying…" is shown meanwhile |
| P11-K6 | Low | Body-side changes during live view can take up to about 2 s to appear (Phase 06 behaviour) | The plan or colour card can briefly show the previous value | Existing. The plan re-computes when the report arrives |
| P11-K7 | Low | Presets cannot be exported or imported between phones | Re-create them on a new phone | Possible later; not requested |
| P11-K8 | Low | The workflow support list scrolls inside its dialog | Lower rows need a scroll | Cosmetic |
| P11-K9 | Low | Lint count includes one Phase 10 style hint (`UseKtx` in `LutLibrary.kt`) | None | Style only |

## Carried over (still open)

- Phase 08 P8-K1: live view pauses during large postview/original downloads. Option B (an explanatory note) still waits for your decision.
- Phase 10: scopes and LUT not verified on a camera picture.
- Phase 06: the original FX30 4 fps cause is not confirmed on hardware.
