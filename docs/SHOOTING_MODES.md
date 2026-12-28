# Shooting modes per camera

Live View and Capture show a mode switch (photo, video, S&Q, automatic, scenes …) **only on Sony cameras without a mode dial**. On a body
with a dial the position of the dial decides, so SCAI shows the mode but does not offer to change it. Unknown models get no switch.

Sources: Sony's Help Guides (`https://helpguide.sony.net/<id>/v1/en/contents/…`, read 2026-12-26) for what each body offers, and the
recordings and tables of libgphoto2 (commit `22a5123`, `camlibs/ptp2/`) for the codes. Code: `core/compat/ShootingModes.kt` (which body has
what), `core/camera/ModeKind.kt` (kinds of modes), `domain/ModeDial.kt` (what is shown), `domain/ShootingModeController.kt` (what is sent).

**NOT VERIFIED with a real camera.** What a connected camera reports always comes first: a mode that the camera does not list is shown as
“only on the camera” or not at all.

## Bodies without a mode dial

| Camera | How the mode is chosen on the body | Modes in Sony's guide | Page |
|---|---|---|---|
| FX30 | MODE button | Photo: Intelligent Auto, P, A, S, M. Movie and S&Q: P, A, S, M or Flexible Exposure. Recall MR1–MR3 | ilc/2220 TP1000885379, TP1000867578, TP1000880954, TP1000844785 |
| FX3 | MODE button | as FX30 | ilc/2210 TP1000885379 |
| FX3A | MODE button | as FX30 | ilc/2510 `201h_using_mode_dial.html`, `0302B_movies.html`, `0302L_slow_quick.html` |
| FX2, FX2B | Still/Movie switch, MENU | Photo: Intelligent Auto, P, A, S, M. Movie: P, A, S, M, Flexible. Memory recall | ilc/2530 `221h_shootingmode.html` |
| ZV-E1, ZV-E10 II | Still/Movie/S&Q switch, MENU | Auto, P, A, S, M, Cam.Set in all three; photo also 7 scenes | ilc/2310, ilc/2430 `221h_still_movie_sq_switch.html`, `221h_shootingmode.html` |
| ZV-E10 | Still/Movie/S&Q button, MENU | Photo: Intelligent Auto, Superior Auto, P, A, S, M, recall, Sweep Panorama, 9 scenes. Movie: Auto, P, A, S, M, recall. S&Q: P, A, S, M, recall | ilc/2070 TP1000201557, …559, …567, …568 |
| ZV-1 II | button, MENU | Auto, P, A, S, M, Cam.Set in all three; 7 scenes | dc/2310 |
| ZV-1F | button, MENU | Auto, P, A, S, M in photo, movie, S&Q | dc/2210 TP1000935818 |
| ZV-1, ZV-1A | MODE button | Auto, P, A, S, M, Sweep Panorama, scenes, MR, HFR (P/A/S/M), Movie (P/A/S/M), Movie Intelligent Auto | dc/1910 TP0002869952; dc/2410 `0302Q_shooting_mode.html` |
| RX0, RX0 II | MENU | Intelligent Auto, Superior Auto, P, M, MR; movie Auto, P, M; HFR P, M | dsc/1710 TP0001408564; dsc/1910 TP0002088211 |
| ILX-LR1 | Still/Movie/S&Q switch, MENU | Auto, P, A, S, M, Cam.Set; scenes; S&Q | ilc/2390 |
| α5000, α5100 | MENU | Intelligent Auto, Superior Auto, P, A, S, M, Movie, Sweep Panorama, scenes | mig/Z001905611; ilc/1430 |
| NEX-5R, NEX-5T | MENU | Intelligent Auto, Superior Auto, P, A, S, M, Sweep Panorama, scenes | manuals 4-437-511-12, 4-469-371-11, seen only as search excerpts |
| QX10, QX100, QX1, QX30 | only from an app | Intelligent Auto, Superior Auto, P; all but QX10 also A and S; photo or movie | dsc/1310; ilc/1440 |
| FDR-X3000, HDR-AS300, HDR-AS50, HDR-AS200V | MENU, buttons | Movie, photo, interval photo, loop recording | cam/1640; cam/1520 |

On the FX30 (firmware 6.00 or later), FX3 (7.00) and FX3A (2.00) the menu item *S&Q → Mode Settings* can be set to *Fixed/Variable*; S&Q
then has no exposure mode of its own.

**FX5** (ilc/2630 `shooting_mode.html`) is chosen by *Shooting Mode* = Custom, Flexible ISO, Cine EI Quick, Cine EI in the full menu, not by
these modes. **FX6 and FR7** cannot be controlled by SCAI. Neither gets the switch.

## Codes

Exposure mode, property `0x500E`. In protocol 3.00 a 32-bit value (group ≪ 16 | number), in 2.00 a 16-bit one
(`config.c` 5050–5117). Tables: M `0x1`, P `0x10002`, A `0x20003`, S `0x30004`, Intelligent Auto `0x48000`, Superior Auto `0x48001`, scenes
`0x58011`–`0x5801C`, MR `0x8020`, Sweep Panorama `0x68041`, movie P/A/S/M `0x78050`–`53`, movie auto `0x78054`, movie flexible `0x78090`,
S&Q P/A/S/M `0x98059`–`5C`, S&Q auto `0x9805D`, S&Q flexible `0x98091`, HFR `0x88080`–`83`, Interval REC `0xC8092`–`97`.

What the recordings show about writing it:

| Recording | List of modes | Writable |
|---|---|---|
| α1 II (3.00, camera has priority) | complete | no |
| α7 V (3.00, phone has priority) | complete | yes |
| ZV-E10, ZV-1, RX0, RX0 II, α5000 and many with a dial (2.00) | yes | yes |
| α7 IV, α6700, α7C II, α7R IV, α1, RX100 VII (2.00) | empty | says yes |
| α7C, α7R V, α7R IIIA (2.00) | – | no |

There is no recording of an FX30 or FX3. When the camera has priority, SCAI asks for priority (`0xD25A` = 1) before it sends the mode the
person tapped, waits until the camera reports the new mode, and says so when it does not. Memory recall appears in no list, so SCAI shows it
as “only on the camera”.

Of several quick taps the last one counts, also when it goes back to the mode that is still shown because the camera has not answered yet.
The strip turns with the tap and shows a small ring beside the mode on its way; the mode is only marked as chosen once the camera reports it.
The row for P, A, S, M of Video and S&Q (or the scenes) comes and goes with the camera's answer, so it stands where neither the modes nor the
shutter move for it: above the modes in Live View, below the shutter on the Capture page (`ModeDialUiTest`).

Wi-Fi cameras with the older Camera Remote API (QX, Action Cam, NEX) report their modes with `getAvailableExposureMode` and
`getAvailableShootMode`; SCAI offers exactly those.

## Sony's own apps

Creators' App ([Help Guide](https://helpguide.sony.net/di-app/ca/v1/en/contents/CA_camera_screen.html)) and Monitor & Control
([Help Guide](https://helpguide.sony.net/promobile/mc/v1/en/contents/basic_control.html)) document remote control for these bodies as well.
