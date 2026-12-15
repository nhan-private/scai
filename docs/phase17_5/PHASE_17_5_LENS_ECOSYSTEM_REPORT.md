# Phase 17.5 — Lens ecosystem report

## Research performed

- **Lens makers' sites** (Sigma, Tamron, ZEISS, Samyang, Viltrox, Laowa, Tokina) were refused by this
  environment's network rules on 2026-12-15. They are not in the new "scai" environment either, so **no lens
  maker document was read**. Nothing in this report is attributed to them.
- **Sony E-mount electronic protocol:** no public specification was found on any reachable Sony page (S1, S5).
  Third-party makers' E-mount lenses are made under licence or by reverse engineering; neither is a source SCAI
  can use.
- **Camera-body-mediated lens data (libgphoto2, O1):**
  - `PTP_OC_SONY_SDIO_GetLensInformation 0x9223` and the event `PTP_EC_Sony_LensInformationChanged 0xC21B` are
    named only. No parser exists in libgphoto2, so the reply layout is unknown.
  - Related properties: focal length 0x5008 (standard PTP, already shown as "N mm"), Zoom 0xD214 ("might be
    focal length * 1.000.000"), focus position 0xD24C, focus distance 0xD004/0xD005, and the aperture
    property 0x5007 (already controlled).
- **Sony Camera Remote SDK (S1):** the release notes mention "focal length in 1 mm steps" and focus position.
  The per-model API reference is not public.

## What SCAI does (checked in source)

| Data | Source | Where shown | Status |
|---|---|---|---|
| Aperture (F-number) | Camera property 0x5007 | Controls, status bar | SIMULATED TEST ONLY |
| Focal length | Camera property 0x5008 | the camera settings list | SIMULATED TEST ONLY |
| Lens model (any maker) | EXIF `LensModel` of transferred photos (`LocalMediaRepository`, `TransferManager`) | Media info panel, "Read from the file" | SOFTWARE VERIFIED on test files; real FX30 file NOT VERIFIED |
| Focal length / aperture / ISO of a shot | EXIF | Media info | same |
| Lens model *live* (before shooting) | 0x9223 | — | **Not implemented:** layout unknown |

## Third-party lenses: what can be said honestly

- Whatever a lens reports to the body (focal length, aperture, lens ID) reaches SCAI only through the body.
  SCAI never talks to a lens directly, and no E-mount lens can be controlled from a phone except through the
  body's own aperture and focus commands.
- Whether a given Sigma or Tamron lens fills the EXIF `LensModel` tag, or reports focal length while zooming,
  depends on the lens and its firmware. This is **NOT VERIFIED** for every brand. The hardware plan step 8
  records it per lens you own.
- Fully manual lenses (many Samyang, Laowa and Viltrox models) report no electronic data. SCAI will show no
  focal length or aperture for them, which is correct behaviour, not a bug.

## Next step that would change this

The Camera Remote Command reference (S3) or the SDK API reference may document the 0x9223 reply. Once you
obtain it (handoff §4), live lens model display is a small, testable addition.
