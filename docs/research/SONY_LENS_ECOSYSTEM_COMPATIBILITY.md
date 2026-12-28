# Sony E-mount lens ecosystem and what an Android app can reach

Research date: 2026-12-01. **This is the thinnest of the reports.** The Sony pages about E-mount
licensing could not be opened (www.sony.com blocked, alphauniverse.com unreachable), no
third-party manufacturer documentation was read, and no electrical-protocol specification exists
in anything that was fetched. Everything beyond the "Verified" column is explicitly labelled.

## 1. The three layers (the distinction the task asks for)

| Layer | What it is | Reachable by an external app? |
|---|---|---|
| **1. Camera-body functions** | Exposure, drive, white balance, focus *mode*, SteadyShot on/off, lens-correction on/off, shutter, recording | **Yes**, through the camera's remote protocol, subject to what the camera reports. SCAI already follows the camera's property table |
| **2. Lens functions mediated by the body** | Aperture (set by the body), autofocus, focus position, zoom, lens-correction data, lens identity | **Partly.** Only what Sony exposes as camera properties or commands. See table below |
| **3. Lens-specific features** | Focus-limiter / AF-hold buttons, switches, custom rings, lens firmware | **No documented path** in anything read. Treat as inaccessible |

An Android app **never talks to the lens**. The lens is electrically connected only to the camera
body; SCAI sees only what the body reports over USB/Wi-Fi.

## 2. What the pages that were read say (Verified)

| Topic | Statement | Source |
|---|---|---|
| Correction depends on the lens | Lens Compensation (Shading, Chromatic Aberration, Distortion, Breathing) "is only available when using an automatic compensation compliant lens"; "Depending on the attached lens, [Distortion Comp.] is fixed to [Auto]"; "Depending on the lens, changes in the angle of view may not be fully compensated for even when [Breathing Comp.] is set to [On]" | FX30 Help Guide, …/TP1000882810.html (S3f) |
| Stabilisation focal length | In Manual SteadyShot Adjust., the user sets a focal length 8–1000 mm: "Check the focal-length index on the lens and set the focal-length." The body does not always know it | …/TP1000885415.html (S3f) |
| Adapters | "You may not be able to use the Mount Adaptor or auto-focus with certain lenses" | …/TP1000844054.html (S3f) |
| Absolute zoom position | The SDK offers "Absolute Position Settings for optical zoom"; **ILME-FX30 is listed** (Ver. 1.13.00) | SDK page (S1) |
| Focus position | "Focus Position Setting which enables remote acquisition of the current focus position and focus sending to an arbitrary position", **ILCE-7CR and ILCE-7CM2 only**; footnote: "The system needs to learn the focus position and setting values for each camera and lens in advance." Later note: the value assigned to `CrDeviceProperty_FocusPositionSetting` "is no longer compatible after updating the camera's system software" | SDK page (S1) |
| Focal length | SDK "remotely acquires focal length information", "Lens focal length in 1mm increments" (ILCE-7CR/7CM2 release note) | SDK page (S1) |
| Zoom control | Zoom status, speed and presets exist (Ver. 1.01.00, 1.05.00 for ILCE-7M4) | SDK page (S1) |
| Lens information operation | `PTP_OC_SONY_SDIO_GetLensInformation 0x9223` exists in libgphoto2's header; its response layout was **not** seen | C1 (community) |

## 3. Function-by-function table

Status uses the matrix vocabulary. "Control path" is the only documented route.

| Function | Control path | Status for the FX30 | Evidence / caveat |
|---|---|---|---|
| **Aperture** | The body sets the f-number; SCAI writes the camera's F-number property | **Partially supported** | Read-only in S and some modes (SCAI already shows a lock and the reason). The *available f-numbers come from the attached lens via the camera*, which SCAI already displays only if the camera reports them. No lens-specific documentation was read |
| **Autofocus mode** | Body property (focus mode, focus area) | **Partially supported** | Body feature; whether a particular third-party lens supports every AF mode is **unknown** |
| **AF start / touch AF** | Remote protocol | **Unknown for FX30** | Not documented in what was read |
| **Focus distance / focus status** | SDK "Focus Position Setting" | **Unsupported/Unknown for the FX30**: documented for ILCE-7CR/7CM2 only, and it requires per-lens learning (S1) | Do not promise a focus-distance readout |
| **Focus status (in focus / not)** | Focus indicator in live view/camera status | **Unknown** | SCAI reports a focus state from the camera; its accuracy on FX30 is untested |
| **Zoom (power zoom lenses)** | SDK absolute zoom position; FX30 listed (Ver. 1.13.00) | **Partially supported (desktop SDK only)** | Needs a zoom-capable lens. Not available to SCAI without the SDK or its PTP commands |
| **Lens identification / metadata** | Not read (a `GetLensInformation` operation is named in libgphoto2) | **Unknown** | Name/focal-length/aperture range *might* be readable; the layout was not read. Do not show a lens name until verified on a camera |
| **Optical/in-body stabilisation** | Camera menu (SteadyShot, focal length) | **Camera function only** | A Sony SteadyShot property may exist in the property table; SCAI shows whatever the camera reports |
| **Lens correction information** | Camera menu; applies only to "automatic compensation compliant" lenses | **Camera function only** | SCAI cannot read or change the correction profile; the *effect* is already in the camera's output |
| **Lens switches / rings / buttons** | None | **Unsupported (no documented path)** | |
| **Third-party lens firmware** | None | **Unsupported** | Done by each maker's own tool, not through SCAI |

## 4. Manufacturers

No manufacturer documentation was read. The table therefore records *what could be established*,
which is nothing beyond the generic body-level behaviour above.

| Manufacturer | Documented in this research | Status for external-app control |
|---|---|---|
| Sony | FX30 Help Guide lens-dependent behaviour (§2); SDK notes on zoom/focus (§2) | Body functions: yes. Lens data: partly, per §3 |
| Sigma, Tamron, Samyang/Rokinon, Viltrox, Zeiss, Laowa, Tokina, others | Nothing read | **Unknown**. Do not assume any property is reported identically |

**Background knowledge, not verified in this session (do not rely on it):** modern autofocus
E-mount lenses from several makers announce themselves to the body over the E-mount electrical
interface and are then driven by the body like Sony lenses; manual-focus lenses (including some
Laowa and Samyang models) have no electronics, so the body reports no lens data for them;
third-party lens-correction support in the body can differ from Sony lenses. Sony's licensing
statements (which makers are licensed and for which features) were **not found**.

## 5. How SCAI should handle third-party lenses

1. **Treat the camera as the single source of truth.** Show an aperture/focus/zoom control only if
   the camera reports the property and lets it be written (this is SCAI's present rule, and it is
   the correct one).
2. **Do not name or assume a lens** until a real camera has shown what `GetLensInformation` (or
   the property table) returns with Sony and third-party lenses. Record it first (see the
   architecture report's compatibility probe).
3. **Never claim focus distance, lens correction or lens switch control.**
4. **Explain, don't hide:** when a control is missing because the camera did not report it, say so
   ("the camera does not report this with the attached lens").
5. **Collect evidence from real bodies + lenses** (a few Sony and third-party lenses on the FX30)
   before writing any lens-specific logic.
