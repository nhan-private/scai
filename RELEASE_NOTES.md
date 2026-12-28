# SCAI 0.8.0-beta (versionCode 19) — 2026-12-28

Three wishes of SCAI's owner, and the reason why SCAI could read so little from newer cameras. Contains everything of 0.7.2, which was
built but never handed over. Updates in place over any 0.6.x and 0.7.x (same signing key). **Not yet tested on a real phone or with a
real camera.**

**Newer Sony cameras report far more.** SCAI asked every camera for Sony's protocol 2.00. Cameras since about 2020 then show only a small
part: in recordings an α7 IV reports 36 settings that way, while an α7S III reports 320 in protocol 3.00. SCAI now asks for 3.00 and goes
back to 2.00 when the camera does not know it. *Settings → Connection → Newest Sony protocol* switches it off.
[Details](docs/PROTOCOL_LEVELS.md).
* Lists of values are read the right way round, and settings that the camera decides itself are shown as locked.
* Shutter speed, aperture and ISO of older cameras are now changed step by step until the wanted value is reached.
* Values whose meaning is unknown are folded away under *Unexplained values* and never changed.

**Live View, new arrangement.** The button for the current mode is large and in the middle: white for photos, red for video; the other one is
smaller beside it, the last photo on the left. With the phone held sideways all buttons stand in one column beside the picture, on one axis.

**Mode switch.** Photo, video, S&Q, automatic, scenes, HFR … on Sony cameras without a mode dial, each with the modes of that model in Sony's
Help Guide: FX30, FX3, FX3A, FX2, ZV-E1, ZV-E10, ZV-E10 II, ZV-1, ZV-1A, ZV-1F, ZV-1 II, RX0, RX0 II, ILX-LR1, α5000, α5100, NEX-5R, NEX-5T, QX and
Action Cam. Cameras with a dial do not get it. [Table](docs/SHOOTING_MODES.md).

**Frames for photos and videos.** Library → Frames: 73 frames with camera, lens, logo and shooting details. [Details](docs/PHOTO_FRAMES.md).
* The cameras and lenses are the makers' own product pictures, loaded by the phone: 96 Sony cameras from α, FX and ZV to VENICE 2 and BURANO, and 450
  lenses of Sony, ZEISS, SIGMA, TAMRON, VILTROX and ARRI. A light or a shadow behind them keeps black cameras visible on black, and white
  lenses on white.
* Tab *Device*: another camera or lens than in the file, with its name, picture and values.
* Group *Shot on*: the camera's name like the device watermark of DJI Mimo, in eleven styles; two follow DJI's own example pictures (logo and
  model in one line, on the picture or on a light bar below it). Nine places for a mark on the picture.
* The same frames for videos. *Straight* keeps size, frame rate, bitrate, sound and camera data; *Compress* lets one choose bitrate, resolution and
  frame rate from 1 fps on. 4:2:2 10 bit, All-Intra and ProRes can be read too. [Formats and quality](docs/VIDEO_FRAMES.md).
  Saving goes on while another app is on the screen. A notification shows how far it is and when it is finished; Android 13 and later ask
  for it with the first camera or the first framed video.
* In full size every pixel of the photo stays what it is: it is copied into the frame, not resampled.
* Frames with a glass pane have a tab *Glass*: from milky over the design to clear, dark or light. The letters stay readable.

**Your name and portrait, once for all.** The card at the top of Settings; the frames of the group *With your name* and *Shot on → With your
portrait* use both. They stay on the phone.

**Clearer glass.** *Settings → Appearance → Glass transparency* now goes beyond the design: 50 % is the look so far, 100 % lets the picture
behind bars and panels through as far as letters on them stay readable.

**Owner.** Settings → About names Trần Đắc Nhân as author and owner.

**Fixed.**
* A screen reader read every dialog as one large button called “Close”. Now it reads the lines one by one.
* Rows that scroll sideways could be shown empty (seen in tests with the row of exposure modes in Capture).
* The names of chosen settings, segments and tabs were pale blue on bright glass, down to 3 : 1 in the dark appearance. They are now at least
  4.5 : 1, like all other text, measured on every page; in the tab bar also with a white picture behind it.
* Videos in 4:2:2 (the best formats of an FX30) and ProRes could have a small picture of coloured stripes or none in the library, because the phone's
  own decoder does not know them. Their pictures now come from SCAI's own decoder.
* Some failures in the background were only written to the log. Now SCAI says that something went wrong.
* On low screens held sideways the full-screen button and the mode button lay over each other, and a note under the info bar or large text pressed
  the row of tools flat. Buttons now keep their size and the graphs get smaller instead.
* A preset used in the first moment after connecting could find the camera's settings missing.
* The record button could go on showing the state from before a tap, until the camera's next report, when two reports came close together.
* When the Monitor page opened in the very moment the camera connected, Live View could be started twice. The second stream went on after the page
  was closed: the camera had to send every picture twice, and the phone went on working. (Found by a test; not known how often it happens on a phone.)
* While Live View ran, the whole Monitor page was built anew up to six times a second: for the frame rate, and for every reading of the camera's
  settings even when nothing had changed. Now only the numbers that change are written again, which leaves more of the phone for the picture.
* With every camera frame the phone drew all buttons, letters and shadows of the Monitor page again. Now they are drawn once and kept. On an
  emulated phone the graphics work per frame fell to a fifth (48 instead of 251 ms; 196 ms in 0.7.1). How much a real phone gains is not known.
* Held upright, the shadow of the info bar darkened the upper edge of the live picture by up to 13 %. It no longer reaches it.
* The last picture could come back onto the screen after the camera had gone or the source had been changed.
* On cameras controlled over Wi-Fi with Sony's older remote API, a page that closed could switch off the Live View of the page that opened.
* The files of a card that is read slowly were shown even when another camera had been connected in the meantime.
* On opening, the library could say "Nothing found" for a moment although nothing had been searched: it judged the files it had just read by the
  empty list before them. A memory card that could not be read was called empty. Now SCAI says so only when the camera has answered.
* Some videos had no small picture in the library: H.265 with 10 bits on phones that have no decoder for it, and videos in SCAI's private library when
  the phone was busy. SCAI's own decoder now reads the picture. A busy phone could also make the frame editor take SCAI's slower decoder for a video
  that the phone can read itself.
* Burst no longer shows as held when the connection ends during the press.
* The page for a USB video device (HDMI capture) could close the app when it was left at once, or when the device was unplugged while it started.
* When not a byte is left on the phone, SCAI's own list of files no longer stops the copying, and marking a favourite no longer closes the app.
* Albums can be deleted, and files taken out of them. The files themselves stay.
* Cameras on Wi-Fi were called "SonyImagingDevice" instead of their name.
* Action Cams in loop or interval recording were switched to an ordinary movie.
* ZV-1F, α5000 and α5100 were described wrongly in SCAI's list of cameras.

# SCAI 0.7.2-beta (versionCode 18) — 2026-12-26

Faults found in another round on emulated phones: one of them was overloaded on purpose, and every picture taken was looked at.
Updates in place over any 0.6.x and 0.7.x (same signing key). **Not yet tested on a real phone or with a real camera.**

**Live View stood still on Android 10.** When a phone is so busy that Android itself cannot put the screen together for more than half
a second, Android 10 can take SCAI's window for dead and never draw it again. Pictures went on arriving and SCAI still answered
touches, but the screen showed the last picture until the phone was turned. SCAI now notices within half a second that it is no
longer drawn, asks Android for a new surface, and goes on. Android 11 and later get such a window back by themselves.

**Marks that could not be seen on a bright picture.**
* Zebra drew white stripes, and what it marks is close to white itself. With the usual level of 95 % nothing showed where the
  picture was overexposed. The stripes on highlights are now dark, and wider.
* The level of Zebra could be set as high as 105 %, but above 100 % it never marked anything. It now ends at 100 %.
* The grid and the other guides, the centre mark and the camera's focus frames have a dark edge, so they no longer disappear in a
  bright sky.

**Messages.**
* When a camera hangs up while SCAI is still connecting over Wi-Fi, SCAI now says that the camera refused the connection, and what to
  check. Before, it said that the Wi-Fi had dropped.
* Numbers in Vietnamese sentences are written with a comma: "5,6". Values that come from the camera stay as the camera writes them.
* The note that the picture is old is read out once, not again with every second that passes.

# SCAI 0.7.1-beta (versionCode 17) — 2026-12-26

Faults found by plugging a simulated camera into Android's own USB port, in emulators. Updates in place over any 0.6.x and
0.7.0 (same signing key). **Not yet tested on a real phone or with a real camera.**

**USB cable.**
* Plugging in the camera while SCAI was closed opened SCAI and connected, but on a phone that was still busy with the first
  screen Android could then close SCAI ("did not then call Service.startForeground()", seen on Android 17). Fixed.
* SCAI asked Android for a 512 KB piece of memory for every read, even for an answer of a few bytes. A phone whose memory is
  broken up into small pieces can refuse that, and connecting or live view then fails. Answers and live pictures now use
  32 KB. Photos and videos still use large reads, and go on with smaller ones when Android refuses.
* Opening SCAI with the camera already on the cable now goes on by itself: SCAI connects, or has Android ask for permission. Before,
  you had to press *Connect* or *Allow*. That is the usual first time: with SCAI closed, Android only shows a quiet notification.
* When the camera disappears from the cable, SCAI no longer claims that the cable was unplugged: the camera may have been switched off.
* The setup guide for the cable mentions OTG: some phones find USB devices only after it is turned on in their settings.
* Unplugging the cable while Android asks is no longer reported as a refusal. Changing the language no longer connects a camera again
  that you had disconnected.
* The cable page says what Android will ask and what to tick, and what to try when the phone does not see the camera: Sony names
  *USB Power Supply*, which has to be off with some cables.

**Live View on a busy phone.** The upper part of the picture could be newer than the lower part, for as long as the phone was too busy to
draw in time: SCAI already wrote the next picture into memory that was still on the screen. Pictures that are on the screen are no
longer touched, and neither are the histogram and the other scopes. The phone's graphics chip also gets only the pictures that are
really shown.

**Live View while a photo arrives.** A large photo holds up the picture for a few seconds, over Wi-Fi for longer. SCAI then showed two
messages on top of each other, and one of them offered to start Live View again, in the middle of the photo. Now one line says
that the picture waits for the photo, and no message on the picture covers another.

**Videos of 4 GB and more.** The standard field for a file's size ends at 4 GB, so SCAI could not check that such a video had
arrived completely. It now asks the camera for the exact size where the camera offers that, and otherwise checks the video's own
structure. The size shown and the check for free space are right as well.

**Player.** A video pauses when headphones are unplugged, instead of going on through the loudspeaker.

# SCAI 0.7.0-beta (versionCode 16) — 2026-12-26

A new interface, every text rewritten, and a check of the whole app on Android itself, in emulators. Updates in place over
any 0.6.x (same signing key). **Not yet tested on a real phone or with a real camera.**

**Interface.** New design in the style of layered glass, with SCAI's own set of 109 icons, light and dark
appearance, new type and motion. Every function is where it was. Design documents: `docs/design/`.

**Language.** All Vietnamese and English texts were rewritten in plain, natural sentences, following a style guide,
a glossary and an automatic check (`docs/localization/`). Error messages say what happened and what you can do.

**Monitor.**
* The tools panel no longer hides the picture; held sideways, the scopes move beside it.
* In low windows (small phones, split screen, large text) the tool strip and the shutter button keep their size.
* Split screen: the tab bar moves to the side and the scopes lie over a corner of the picture, so the picture stays large.
* Android 10: the picture keeps its full size when you turn the phone while it runs; before, it shrank to a small stamp.
* The buttons on the picture now have dark glass, so you can see them against a bright sky too.
* A tap on the histogram, on a panel or on the tab bar no longer moves the camera's focus. A tap anywhere on the picture does.
* Back first leaves full screen, then returns to the main page, and only then leaves SCAI.

**Connecting over Wi-Fi.**
* The steps in the app now also name *Wi-Fi Connect*, which is off on a new FX30, and the network the camera creates itself, with
  Sony's advice that 5 GHz is faster and steadier there. The cable page says how to keep the camera from drawing the phone's battery.
* When the phone was off Wi-Fi and comes back, SCAI connects to the camera again at once. Before, it gave up after about
  half a minute and stayed disconnected.
* No Wi-Fi around? The camera can join this phone's own hotspot, and SCAI now finds it there. Before, the search ended at once
  because the phone itself was on no Wi-Fi network.
* Phone and camera on the same router: SCAI now also finds a camera that does not announce itself, or whose router does not
  pass that on. Before, you had to type in its IP address.
* After the phone's Wi-Fi had gone, SCAI could not connect over any other network until it was restarted. It can now.
* With a VPN on the phone, SCAI no longer insists on a way that Android blocks, and names the VPN when the camera cannot be reached.
* Searching over Wi-Fi while a camera is connected by cable no longer hides that camera. Joining the camera's own Wi-Fi now
  changes over to it, works again the second time, says so when no camera answers there, and can be cancelled; before, the page
  could stay at "Connecting". A password that Android does not accept no longer closes the app.
* A camera that was switched off, for example to change its battery, is found again by itself while SCAI is open
  (for at least ten minutes; after that, *Try again*).
* Live View now says why the connection ended and offers *Try again*. Without Wi-Fi the message names the phone, not the
  camera's settings.
* *Try again* did nothing when the cable was out or no camera had been chosen; it now goes to the search.
* *Stop reconnecting* works at once, even in the middle of an attempt.
* Connecting by address: if no camera answers, the reason stays under the address until you change it.

**Privacy.** A Wi-Fi search no longer asks for the location permission. Only Android 10 and 11 still ask, for
Bluetooth, and SCAI now explains why first. On Android 13 and later, the question about notifications comes once a
camera is connected and no longer covers the first screen.

**Library.** When you delete a photo that another app saved, Android asks you once more. If you say no, the photo now
keeps its favourite mark and its albums. Files that could not be deleted are reported. Thousands of files
can be deleted at once; sharing that many shows a message instead of closing SCAI.
On Android 14 and later you can let SCAI see only some photos: it shows those, and *Choose more* adds others. Before, it
said that access was refused. Opening a photo shows its small picture at once.

**Saving.** *Original file* now means the original on newer cameras too. A new FX30 is set to send the phone a small 2M copy
of the JPEG only; before, SCAI saved that copy and called it the original. SCAI now sets *Save Image Size* and *RAW+J Save
Image* on the camera to what you chose in its settings, and tells you when it changed something. If the camera refuses, the
photo is marked as a small copy and SCAI says where to change it. What you choose on the camera afterwards stays.
A photo that arrives in the first moment after opening SCAI is no longer at risk of being taken for a leftover and deleted. The notification always ends with the final count, also when many files arrive quickly.

**Videos.** SCAI has its own player in the new design: first picture, play and pause, a slider for the position. It fixes
a fault on Android 10 and 11 (the page behind showed through while a video played) and AVCHD videos that were
stretched. The position is kept when you leave SCAI for a moment.

**Shooting.** SCAI now keeps the camera's shutter pressed until the camera has focused, as a finger does. Before, it let go at
once, and a camera set to focus priority may then take no photo. If the camera finds no focus, SCAI says so. With *Camera card
only*, SCAI no longer waits 35 seconds for a photo that cannot arrive.
A burst and autofocus now always stop when you let go, even if you turn the phone or disconnect meanwhile. A long press
takes a photo when the camera has no burst, and starts or stops recording on the record button; before, it did nothing.

**Diagnostic report.** It is now sent as a text file, because after a long session it can be too long to share as text.
New: *Save report*.

**Accessibility.** Every control has a spoken name and at least 44 × 44 dp to touch; text contrast is at least
4.5 : 1; text up to 200 %; with a keyboard, a clear ring shows where you are, it is never hidden behind the tab bar, and
shutter and autofocus work with Enter and Space; *Reduce motion* also follows the Android setting. On older Android
versions, the Menu key of a keyboard no longer freezes the app.

**Checked on:** see `docs/design/TEST_REPORT.md`.

# SCAI 0.6.7-beta (versionCode 15) — 2026-12-24

**Fixes the crash that closed SCAI on every launch.** Every version from 0.6.0-beta to 0.6.6-beta had it, on
every Android phone. Updates in place over any earlier 0.6.x (same signing key).

* **Cause:** the code that translates messages used a text pattern with an unescaped `}`. Android's pattern
  engine refuses it; the desktop Java that runs the unit tests accepts it. So all tests passed while the app
  closed as soon as the first text was drawn. Found by installing the released APK on an Android 10 emulator.
* **Checked:** the signed release APK was installed over 0.6.6-beta on the emulator, opened, and every tab was
  opened without a crash.
* **Prevention:** a new test (`AndroidRegexTest`) applies Android's stricter rule to every pattern in the source,
  and opening the signed APK on an emulator is now a release step (`docs/RELEASE.md`).

# SCAI 0.6.6-beta (versionCode 14) — 2026-12-16

**This version still crashes on opening; use 0.6.7-beta or later.** It was released after a beta-test report that
0.6.5-beta installed but **closed immediately on opening**, before the cause was known, to make the cause
visible. (Correction, 2026-12-24: an earlier text here said the problem could not be reproduced in the build
environment. It could: an emulator works there, and it had not been tried.) Updates in place over 0.6.5-beta (same signing key).

* **Crash report screen:** if SCAI closed unexpectedly, the next launch shows the error report with
  **Copy**, **Share** and **Open SCAI** buttons. It uses plain Android views, so it works even when the normal
  UI is what fails. If start-up itself fails, SCAI no longer closes; it shows the report instead.
* Release builds keep line numbers, so a report can be mapped back to the source exactly.

# SCAI 0.6.5-beta (versionCode 13) — 2026-12-15

Phase 17.5 research and implementation. **Not hardware-verified.** Updates in place over 0.6.4-beta
(same signing key). Reports: `docs/phase17_5/`.

* **AVCHD (.MTS / .M2TS) playback:** these files now open in the viewer. SCAI hands Android's own MPEG-TS
  reader a repacked view of the file (192-byte AVCHD packets shown as standard 188-byte packets) without
  copying or changing it. Whether a given phone decodes the video and AC-3 audio inside is NOT VERIFIED;
  if it cannot, the viewer now says so instead of showing a blank screen.
* **RAW (ARW) decoding:** a new button in the viewer decodes the RAW sensor data itself (uncompressed and
  compressed ARW 2.x) into a basic picture with automatic white balance and uncalibrated colour. Lossless
  compressed ARW (offered by newer bodies) is refused with a reason and the embedded preview stays.
* **More camera settings named:** shutter type, silent mode, APS-C/Super 35 crop, JPEG quality, still file
  format, PC save format and size, shutter lag timing and focus indication now show names instead of codes
  (value tables from libgphoto2). Movie format, recording setting and picture profile remain codes.
* **Diagnostics export:** lists the video profiles the phone's decoders declare (H.264 4:2:2, HEVC Main 10,
  etc.), so one export shows whether the phone can play FX30 XAVC files.
* **False colour on S-Log3 / HLG signals fixed:** when scopes measure the camera signal, the zones are now placed
  in scene stops (18 % grey ± 1/6 stop, +1 stop, no light, clipped), following ARRI's published method. Before,
  Rec.709 bands were applied to log codes, and "+1 stop" could be about 1.5 stops off. Rec.709 is unchanged.
* MXF files and unplayable videos now show an explanation in the viewer.

# SCAI 0.6.4-beta (versionCode 12) — 2026-12-15

Phase 17 quality pass. **Not hardware-verified.** Updates in place over 0.6.3-beta (same signing key).
Reports: `docs/phase17/`.

* **Vietnamese:** 12 messages that still appeared in English (USB/Wi-Fi/Bluetooth setup help, live view
  and recording notices) are now translated, and "Live View" is written the same way everywhere. A new
  test fails the build if a screen text has no Vietnamese translation.
* **LUT library preview:** with USB Streaming / a capture card and a LUT already on, the preview of
  another LUT was drawn on top of the converted picture (two LUTs stacked). It now uses the reference
  chart in that case.
* **Privacy:** SCAI's private data (presets, transfer history, settings, crash log) is excluded from
  Android 12+ phone-to-phone transfer as well as cloud backup.
* No change to the screens' layout.

# SCAI 0.6.3-beta (versionCode 11) — 2026-12-15

Phase 16 security and reliability work. **Not hardware-verified.** Updates in place over 0.6.2-beta
(same signing key). Reports: `docs/phase16/`.

* **Wi-Fi Remote API cameras (older models):** Android 9+ blocks unencrypted HTTP by default, and these
  cameras only speak HTTP. SCAI now allows HTTP but its code refuses any address that is not on the local
  network, so the app cannot be used to talk HTTP to the internet. Before this, those cameras could not
  have connected on a real phone.
* **Disconnect really disconnects:** pressing Disconnect, or connecting another camera, while SCAI was
  waiting to retry a dropped link could make it reconnect the old camera. Fixed.
* **Diagnostics export:** the camera serial number is now masked (only the last 2 characters show).
* **Camera replies are size-limited,** so a misbehaving device on the network cannot exhaust memory.
* **Low memory:** when Android asks apps to free memory, SCAI drops its thumbnail caches (they reload when
  needed). Files, LUTs and settings are never touched.
* Fewer folders are shareable through SCAI's file provider.
* No change to the screens.

# SCAI 0.6.2-beta (versionCode 10) — 2026-12-15

Phase 15 compatibility work. **Not hardware-verified: no camera has been tested with SCAI.** Updates in
place over 0.6.1-beta (same signing key). Reports: `docs/phase15/`.

* **Camera identification:** a model string that SCAI does not know is no longer matched to an older
  model whose code starts the same way. Before, the α7 V ("ILCE-7M5") was shown as the 2013 α7, and
  an unknown "ILCE-7S…" body as the α7S. Unknown models now show as unknown.
* **α7 V (ILCE-7M5)** is listed, from Sony's Help Guide (USB remote shooting, MTP, USB Streaming,
  Wi-Fi remote shooting with access authentication, Bluetooth remote). Not tested with SCAI.
* No change to live view, controls, transfer or the screens.

# SCAI 0.6.1-beta (versionCode 9) — 2026-12-14

Phase 14 performance work. **Not hardware-verified.** Updates in place over 0.6.0-beta (same signing key).
Reports: `docs/phase14/`.

* **Live view with sharpening:** the picture is no longer read back from a bitmap before sharpening,
  and a log/LUT view that sharpening replaces is no longer filled first. Same pixels on screen (tested);
  in the build-computer benchmark (with the peaking change below), S-Log3 view + sharpening went from 18.0 to 13.2 ms per frame,
  "everything on" from 28.6 to 20.9 ms and "everything + LUT" from 35.4 to 28.2 ms (medians of 5 runs; a phone will differ).
* **Focus peaking:** the edge test no longer branches on the sign of each difference. Same marks; on
  the build computer its speed stopped depending on what the JIT had seen before (9–12 ms → 2–4.5 ms
  per frame in that case).
* **Diagnostics:** a new "device health" block in the export — battery level and drain per hour,
  battery temperature, Android thermal status and headroom, the app's CPU use, memory, threads and
  open files since live view started. It lets the FX30 session measure battery and heat.

# SCAI 0.6.0-beta (versionCode 8) — 2026-12-13

Engine work of Phases 05–13. **Not hardware-verified.** Updates in place over 0.5.x (same signing
key). Reports: `docs/phase05/` … `docs/phase13/`; decisions: `docs/phase13/PHASE_13_AUTONOMOUS_DECISION_LOG.md`.

* **Live view (Phase 06):** removed the fixed 250 ms wait that capped live view at exactly 4 fps in
  the simulator; adaptive request pacing; less allocation; recovery after repeated dropouts.
* **Camera control (Phase 07, 11):** busy retries, out-of-date warnings, support classification,
  photo/video workflow and presets that are checked against the camera before they are applied.
* **Capture and transfer (Phase 08):** storage checks, date folders, card delete in MTP mode.
* **Monitoring (Phases 09–10):** clipping warnings, peaking noise filter, sharpening, screen lock,
  guides, waveform/vectorscope, a `.cube` LUT library.
* **Library (Phase 12):** filters, sorting, metadata with its source, rename, storage panel.
* **Phase 13:** camera focus magnifier when the camera lists its keys; a note while live view
  pauses for a photo download; transfer history kept when the list is cleared; RAW previews upright.
  Transfer database v2.

# SCAI 0.5.1-beta (versionCode 6) — 2026-12-01

Measuring build for FX30 testing (Phase 1 of the correction plan). **No camera behaviour changed.**
Updates in place over 0.5.0-beta (same signing key).

* Diagnostics report (Connect → Info → Copy/Export) now includes: USB link speed (SuperSpeed vs
  USB 2.0), a camera probe (DeviceInfo, Sony SDIO version, operations, live-view status/quality
  properties), live-view loop measurements (fps, lock wait, request time, JPEG size, non-JPEG/busy
  replies), phone-side pipeline counters, and per-operation PTP statistics.
* Info card shows link, live-view fps/size and request time without exporting.
* Export now includes the last-crash section, like Copy.
* Details: [docs/research/PHASE1_DIAGNOSTICS.md](docs/research/PHASE1_DIAGNOSTICS.md).

# SCAI 0.5.0-beta (versionCode 5) — 2026-12-01

Beta for testing with the FX30. **Not hardware-verified.** Full report:
[docs/RELEASE.md](docs/RELEASE.md).

* **Monitoring tools:** RGB histogram, waveform parade, false-colour legend, measuring the
  displayed image or the camera signal, LUT delete; accuracy-tested modules (STEP 6).
* **Remote shooting & media:** bracket hold, multi-image drive modes, ordered burst; captures never
  lost when a destination fails; Auto Transfer per link; interrupted-transfer recovery; card
  preview; Save to Gallery (STEP 7).
* **UI:** monitor exposure strip, adjustment panels, record/shutter on the Monitor, lighter glass
  rendering (STEP 8).
* **Stability:** live view stops in the background; settings use a latest-wins queue; one
  recording state; transfer states always published (STEP 9).
* **Release fixes:** saving to Gallery failed on Android 10 because of the pending-item size
  check (found by the emulator install test); audio meters request the microphone permission
  and show their errors; slower background property polling for battery (STEP 10).
* **Signed with a new key:** uninstall 0.4.0 / 0.3.0 first.

# SCAI 0.4.0 (versionCode 4) — 2026-11-30

A complete rebuild of SCAI as a Sony camera companion. Application id `app.scai` is unchanged;
0.3.0 settings, language and imported LUTs are migrated automatically.

## New
* **Direct photo saving:** shutter in SCAI → original JPEG/HEIF/RAW/RAW+JPEG transferred,
  verified (size, file signature, stored size, SHA-256) and published to Gallery
  (Pictures/SCAI), SCAI's private library or a folder you choose. Photos taken with the
  camera's own shutter button are saved too while connected over PC Remote.
* **Auto Transfer & Transfer Center:** JPEG/RAW filters, original or optimized preview, Wi-Fi/
  USB toggles, video transfer, auto-import of new card files, queue with pause/resume,
  automatic retries, progress & speed, history with verification results, duplicate detection.
* **Remote control:** USB "PC Remote" (PTP), Wi-Fi PC Remote (PTP/IP) and Wi-Fi Camera Remote
  API. Exposure, white balance/Kelvin, focus, drive/bracketing, file format and every other
  property the camera reports; half-press AF, touch AF, MF drive, burst, self-timer, movie
  start/stop.
* **Connectivity:** USB mode detection, Wi-Fi discovery (SSDP), manual address, in-app join of
  the camera's Wi-Fi, Bluetooth LE remote, automatic reconnection, diagnostics export,
  foreground service for background sessions/transfers, crash log.
* **Monitoring:** live view from remote cameras in addition to UVC/HDMI; RGB histogram,
  RGB parade, low zebra, exposure meter, USB audio meters, quarters/crosshair grids, more
  aspect guides, anamorphic desqueeze, magnification/focus assist.
* **Library:** SCAI or all-device media, photos/RAW/videos, favourites, albums, search, sort,
  full-resolution viewer, EXIF and video metadata, batch share/export/delete, camera-card
  browser with verified import.
* **Liquid Glass interface:** new design system (blurred glass, adaptive tint, specular rims),
  six-section navigation with a liquid tab indicator, landscape side rail, tablet layouts,
  spring animations, reduced-motion and reduced-transparency support, haptics.
* Camera compatibility database for 82 Sony models with per-feature classification.

## Changed
* MTP imports are now verified and de-duplicated; RAW files go to Pictures (not Downloads).
* Language follows the device when not set (Vietnamese and English).

## Known limitations
See [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) — notably: not yet tested with a
physical camera, and the release APK cannot update 0.3.0 in place without the original key.
