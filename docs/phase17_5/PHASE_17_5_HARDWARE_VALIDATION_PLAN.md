# Phase 17.5 — Hardware validation plan

This plan adds the Phase 17.5 checks to the existing hardware procedures. Run the Phase 15–17 handoff steps 1–25
first, or together with these. Every result starts as **NOT VERIFIED**. Nothing in this phase has been run on
a camera or a phone.

**Equipment:** Sony FX30 (note the firmware version: MENU → Setup → Setup Option → Version), USB-C cable that
carries data, the Android phone with SCAI 0.6.5-beta, an 18 % grey card, and at least two lenses (one Sony,
one third-party if you have it).

**After every step**, tap "Export diagnostics" on the Connect screen (as in earlier phases) and name the file `p175-stepN`.

| Step | What to do | What to look for | Result |
|---|---|---|---|
| 1 | Connect the FX30 by USB (camera menu: USB Connection Mode = Remote Shooting). Start live view for 2 minutes. | Export: `loop.frames_per_s`, `loop.reply.not_ready`; compare with your earlier ~4 fps | NOT VERIFIED |
| 2 | In the export, read the new **decoder report** section | Which H.264 / HEVC decoders exist, hardware or software, max size, and whether HEVC Main 10 and 4:2:2 profiles are listed. Send this section to me. | NOT VERIFIED |
| 3 | Open SCAI's camera settings list (the same place ISO and white balance are changed). Look for Image stabilization, Silent mode, Shutter type, Shutter lag, APS-C/S35 crop, JPEG quality, File format, PC save size/format. Change each one **on the camera body** and watch SCAI update. | Each name shown by SCAI matches the camera's own menu. Any mismatch: note the property, the camera's menu value and SCAI's text. | NOT VERIFIED |
| 4 | Change Shutter type and JPEG quality **from SCAI** (only if SCAI offers them) | The camera menu shows the new value | NOT VERIFIED |
| 5 | Take a photo in RAW + JPEG with "PC save image" set to Original | Both files reach the phone's gallery; no "Code 0x…" in the capture summary | NOT VERIFIED |
| 6 | Set the camera's RAW file type to **Uncompressed**, take one RAW; then **Compressed**, take one; then **Lossless Compressed** (if offered), take one | All three transfer | NOT VERIFIED |
| 7 | Open each RAW from step 6 in Library → tap the **RAW** button ("Decode RAW data") | Uncompressed and Compressed: an image appears with the note "Basic RAW decode (uncalibrated colour)". Lossless: a clear message and the embedded preview. Note: decode time (rough), any wrong colours, stripes or wrong crop. Send one ARW of each type if possible. | NOT VERIFIED |
| 8 | Take one photo with each lens. Open each in Library → Info. | Lens model, focal length and aperture shown from EXIF. Note any lens whose name is missing or wrong. | NOT VERIFIED |
| 9 | Video mode, Picture Profile with S-Log3 (PP8/PP9). Fill the frame with the grey card at correct exposure. In SCAI: Scopes source = camera signal, input profile = S-Log3, turn on False Color. Then open the lens by +1 stop. | At correct exposure the card shows **green**; at +1 stop it shows **pink**; the legend lists the S-Log3 zones. Compare with the camera's own zebra/meter if you use them. | NOT VERIFIED |
| 10 | Open the Video settings in SCAI. For Picture Profile, Recording setting and File format, step through each value in SCAI and write down the camera menu name for each "Code 0x…". | A list of code → menu name pairs; I will add them to SCAI. | NOT VERIFIED |
| 11 | Record a short clip in XAVC S HD and (if available) XAVC S 4K / XAVC HS. Transfer and play each in Library. | Which clips play; any error text. Compare with the decoder report (step 2). | NOT VERIFIED |
| 12 | If you have an older camera or a card with AVCHD clips (.MTS), copy one to the phone and open it in Library | The clip plays with sound, or a clear error | NOT VERIFIED |
| 13 | Live view with every monitoring tool + a LUT for 5 minutes | Export: frame rate and frame time with tools on; phone temperature | NOT VERIFIED |

**Other cameras.** If you can borrow any of α7 IV, α7S III, FX3, α6700 or an older body (α7 III, α6400),
repeat steps 1, 3, 5, 7 and 10. The model and firmware in each export let me record the result per body in the
compatibility matrix.

**What I need back:** the export files `p175-step1` … `p175-step13`, the step 10 list, and (if possible) one ARW
file of each compression type.
