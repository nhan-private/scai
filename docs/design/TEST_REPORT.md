# SCAI 0.7.2-beta: test report

2026-12-26. What was checked before this version was handed over, how, and what is still unknown.

> **No real camera and no physical phone was available.** Everything below ran on a computer: unit and UI tests, a
> simulated Sony camera, and Android emulators running the signed release file. Hardware results stay
> **NOT VERIFIED** until the FX30 test in the user guide has been done.

## 1. Result

| Area | Result |
|---|---|
| Unit, integration and UI tests | 713 run: 709 pass, 3 skipped on purpose (a tool, a timing helper and one test that cannot end on this computer), 1 fail. The one that failed was new and too strict about a number that depends on how busy the computer is. Corrected, it passed 25 times in a row with four other programs keeping the computer busy |
| Android lint | 0 errors, 44 warnings |
| Release file | signed with the same key as 0.6.x, `apksigner` and `zipalign` pass |
| Opens on Android 10, 12, 13, 14, 15, 16 (emulators) | 10, 13 and 15: pass. 12 and 14: checked with 0.6.7-beta only so far. 16: the emulator did not finish starting on this computer, not checked |
| Different usage conditions (section 3) | every condition that was tried passes; which ones, and with which build, is in section 3 |
| Live view speed after the redesign (section 5) | 30.0 frames per second in all 8 combinations of tools, on a computer |
| Text contrast, both appearances | at least 4.56 : 1 on every surface, also over a pure white picture (required: 4.5 : 1) |
| Touch area of every control | at least 44 × 44 dp |

## 2. Android versions

The signed release APK is installed on a wiped emulator, opened, taken through all six tabs, turned sideways, sent to
the background while Android asks for memory, killed by Android and opened again.

| Android | Build | Opens, all six tabs | Sideways, background, killed and reopened | English and Vietnamese |
|---|---|---|---|---|
| 10 | the file handed over | pass | pass | pass |
| 12 | 0.6.7-beta, not yet this version | pass | pass | pass |
| 13 | an earlier build of this version | pass | pass | pass |
| 14 | 0.6.7-beta, not yet this version | pass | pass | pass |
| 15 | the file handed over | pass | pass | pass |
| 16 | none | the emulator did not finish starting within 25 minutes | | |

## 3. Usage conditions

Checked on the emulators with the signed release build. ¹ = with an earlier build of this version. The builds after it
changed how SCAI finds and keeps the connection, how it takes and saves photos, and the look of the buttons on a picture. ² = with
the build before the last one, which differs from the file handed over only in the search by address and in one message. "–" = not
tried on that Android version.

| Condition | Android 10 | Android 13 | Android 15 |
|---|---|---|---|
| Light appearance on all six tabs; light to dark while SCAI is open | pass ¹ | – | pass ¹ |
| Text at 200 % | pass ¹ | pass ¹ | pass ¹ |
| Small phone (320 dp), tablet upright and sideways, split-screen size | pass ¹ | – | pass ¹ |
| Keyboard only; the Menu key, which once froze the app on Android 10 | pass ¹ | – | pass ¹ |
| 900 random taps, swipes and keys | no crash ¹ | no crash ¹ | no crash ¹ |
| Permissions refused once and twice; only some photos allowed | – | – | pass ¹ |
| Airplane mode with a search | pass ¹ | – | – |
| Battery saver on all tabs; screen off and deep sleep | pass ¹ | – | – |
| Phone almost full (160 MB left) | pass ¹ | – | – |
| Screen destroyed in the background (developer option) | pass ¹ | – | – |
| Library with sample files: a JPEG, an MP4 and an AVCHD video opened, both videos played | pass ¹ | JPEG and MP4 opened ¹ | pass ¹ |
| Update over 0.6.7: installs, opens, keeps the settings | pass (settings ²) | – | installs and opens |
| Nothing is drawn while a page is at rest, so that the battery is not used for nothing | – | – | pass ¹ |

**With the simulated camera over Wi-Fi**, on Android 10 and on Android 15:

| Step | Result on both |
|---|---|
| Connect by address; the camera's saving settings are changed to SCAI's and the user is told | pass ² |
| Live view; phone turned while it runs; upright again | pass ² |
| Full screen and Back | pass (Android 10 ², Android 15 with the file handed over) |
| Photo with the app: shutter kept until the camera has focused (755 and 552 ms), RAW and JPEG arrive | pass ² |
| Photo with the camera's own button: the original arrives, not the small copy (509,652 bytes) | pass ² |
| All three files are in the phone's gallery; the notification says so | pass ² |
| 26 seconds in the background; screen off and on: the live view goes on | pass ² |
| The phone loses its network, then has it again: SCAI connects again by itself | pass ² |
| Phone and camera on the same router, the camera does not announce itself | found by its address, connects, live view runs |
| Camera on the phone's own hotspot (built from virtual network cards) | found, connects, live view runs; when the hotspot goes off, the page says that the phone has no Wi-Fi |

## 4. The USB cable, on Android itself

Until 0.7.0 the cable had only been tried with a scripted device in unit tests. For 0.7.1 the simulated camera was plugged into
**Android's own USB port**: the kernel of the emulated phone has a virtual USB port (`vhci_hcd`), and Android sees a camera on it like
one on a cable. It reads its descriptors, asks its questions, opens SCAI by itself and hands it the USB functions a real camera would
get. The camera behind it is a simulation (vendor 054C, "ILME-FX30"), so this checks SCAI and Android, **not a real FX30**.

**What Android asks** (Android 12, a complete phone in Vietnamese, with an earlier build of 0.7.1):

| Step | Result |
|---|---|
| First time, SCAI closed, camera plugged in | Android opens nothing. It only shows a quiet notification: "Đã kết nối với ILME-FX30 / Nhấn để xem tệp" |
| SCAI opened after that | Android's question comes by itself: "Cho phép SCAI truy cập ILME-FX30?" (0.7.0: nothing happened until *Allow* was pressed) |
| Question refused, or left with the Home button | SCAI says what to do; *Allow* brings the question back |
| "Luôn mở SCAI khi kết nối ILME-FX30" ticked, then OK | SCAI connects and the live view runs |
| Cable out, SCAI closed, cable in again | SCAI opens by itself and connects, without another question |

**The connection** (Android 17; ¹ = with an earlier build of 0.7.1, ² = with the file handed over. The builds after ¹ changed how live
pictures are kept in memory, some texts, and the player, but not the connection):

| Step | USB 2 speed | USB 3 speed |
|---|---|---|
| SCAI closed, camera plugged in ("always open SCAI" chosen earlier) | SCAI opens and connects by itself, live view runs ¹. 0.7.0: Android closed the app at this point (section 6) | the same ¹ |
| SCAI open, camera plugged in | connects by itself, 5 seconds after it was plugged in ² | – |
| Largest single read while the live view runs | 32 KB ² (0.7.0: 512 KB) | 32 KB ¹ |
| Photo with the app: the shutter is held until the camera has focused | RAW and JPEG arrive and are saved ². A second photo with exactly the same bytes is recognised and not saved twice ² | saved ¹ |
| Photo with the camera's own button | the original arrives, every byte the same (SHA-256) ¹ | arrives ¹ |
| Cable pulled out while the live view runs | SCAI says that the cable is out; plugged in again, it connects by itself ¹ | the same ¹ |
| The live view while the phone is overloaded: every picture has one plain colour, another one every 40 ms, so a screen with two colours was put together from two pictures | none of 11 screens ¹. 0.7.0's way of drawing: 3 of 7 | – |
| Memory, just after the live view | 75 MB, 208 MB with everything shared ². Android 17 allows an app 2 GB while it is on the screen | – |
| 45 seconds in the background, 45 seconds with the screen off | the connection stays, the live view goes on ¹ | – |
| The camera stops answering; refuses a transfer; leaves out the empty packet at the end of a transfer | SCAI recovers by itself each time ¹ | – |
| The memory card over the cable (USB mode MTP): list, then *Copy all* | 4 photos and 3 videos (9.7 MB) in the gallery, every byte the same (SHA-256) ¹ | – |

## 5. Live view speed

Measured with this version's code on a computer (4 cores, no graphics chip), not on a phone and not with a camera.

**Pictures arriving 30 times a second, with the tools working on every one** (1024 × 680, `MonitoringToolsBenchmark`):

| Tools switched on | Shown per second | Time per picture (middle / slowest 5 %) | Most it could show per second |
|---|---|---|---|
| none | 30.0 | 2.7 / 3.7 ms | 309 |
| focus peaking | 30.0 | 9.3 / 10.8 ms | 117 |
| sharpening | 30.0 | 8.6 / 11.7 ms | 106 |
| S-Log3 view and sharpening | 30.0 | 10.2 / 11.5 ms | 95 |
| LUT and sharpening | 30.0 | 16.9 / 22.4 ms | 54 |
| peaking, zebra and sharpening | 30.0 | 11.1 / 12.3 ms | 86 |
| all tools and scopes | 30.0 | 15.5 / 16.9 ms | 59 |
| all tools, scopes and a LUT | 30.0 | 23.9 / 31.1 ms | 41 |

**Against the simulated camera** (`LiveViewEngineBenchmark`): a camera with a new picture every 33 ms gives 28.8 to 29.6
pictures a second on the screen, no picture is dropped, and a picture is shown about 3 ms after it has arrived. While SCAI also
reads the camera's settings it is 28.4, and 22.8 when a setting changes on the camera ten times a second. A camera with a new
picture every 66 ms gives 14.6. 25 connections in a row leave memory, threads and open files where they were
(`LongSessionSoakTest`).

## 6. Problems found by these checks, and fixed

| Problem | Found by | Fix |
|---|---|---|
| 0.7.1 and before, on Android 10: after the phone had been too busy for half a second to put the screen together, the live view stood still until the phone was turned. Pictures went on arriving, and SCAI still answered touches | Android 10 emulator under load, then Android's own source code: its drawing code lets go of the window's surface and never asks for a new one. Provoked on purpose by holding up the part of Android that puts the screen together (`tools/emulator/holdup.sh`): 28 pictures in 6 seconds before, none afterwards | SCAI notices a drawing that Android has announced and then left out, and asks for a new surface (`FrozenWindowGuardTest`). The same check: 28 pictures in 6 seconds before, 22 and 28 afterwards |
| 0.7.1 and before: Zebra marked overexposed areas with white stripes, and what it marks is close to white itself. With the usual level of 95 % nothing could be seen | Android 16 emulator, a picture taken with the tool switched on | dark, wider stripes. Every tool and guide is now measured on the picture, 21 of them (`MonitorWithCameraTest`); before, the check ended with "switched on" |
| 0.7.1 and before: the level of Zebra went up to 105 %, but nothing is ever marked above 100 % | reading the code for the point above | the level ends at 100 % |
| 0.7.1 and before: the grid, the centre mark and the camera's focus frames were only white and disappeared in a bright sky | the same | a dark line on both sides of each; contrast at least 2 : 1 on pure white, and 3 : 1 for the centre mark and the stripes (`MonitorWithCameraTest`) |
| 0.7.1 and before: when a camera hung up while SCAI was still connecting over Wi-Fi, SCAI said that the Wi-Fi had dropped | Android 16 emulator, camera on the phone's hotspot | "The camera refused the connection", with what to check (`SearchAndJoinTest`) |
| 0.7.0: a camera plugged in while SCAI was closed opened SCAI, connected, and then Android could close it ("did not then call Service.startForeground()") | Android 17 emulator with the virtual USB port | SCAI starts its background service in the way that has no deadline while SCAI is on the screen (`CameraSessionServiceStarterTest`) |
| 0.7.0: every read over USB asked the kernel for 512 KB in one piece, also for an answer of a few bytes. A phone whose memory is broken up can refuse that | the same, reading the kernel's code | 32 KB for answers and live pictures; larger reads only for photos and videos, and smaller ones when Android refuses (`UsbPtpTransportTest`). No refusal was seen on an emulator |
| 0.7.0: a video of 4 GB or more was saved without checking its length, because the standard field for the size ends there | reading the code for the point above | SCAI asks the camera for the exact size, or checks the video's own structure (`VerificationTest`). Whether a Sony camera offers the exact size over USB is not verified |
| 0.7.0 and before: on a busy phone the live picture could be put together from two pictures, the upper part newer than the lower one. The bitmaps were used again in turn, also one that Android had not finished drawing | Android 17 emulator, pictures of every step: one showed the upper half of second 22 and the lower half of second 17 | a bitmap is written again only when no page shows it any more, and the data behind the scopes likewise (`LiveViewHandoffTest`; counted on the emulator, section 4) |
| 0.7.0: while a large photo arrived, two messages lay on top of each other, and the lower one offered to start the live view again in the middle of the photo | Android 17 emulator with the virtual USB port, pictures of every step | the wait for a photo is a state of its own, and all notes stand below each other (`LiveViewHealthTest`, `LiveViewPipelineTest`, `MonitorWithCameraTest`) |
| Every version from 0.6.0 to 0.6.6 closed on opening | opening the released file on an emulator | 0.6.7: text pattern corrected; `AndroidRegexTest`; opening on an emulator is a release step |
| A Wi-Fi search asked for the location permission without needing it | reading the permission list against each Android version | the question is gone; Bluetooth on Android 10 and 11 still needs it, and SCAI now says why first |
| Answering "no" to Android's delete question still removed the photo's favourite mark and albums | reading the code against Android's rules | marks are removed only after the file is gone (`GalleryDeleteTest`) |
| Android 16 refuses a delete question for more than 2,000 files | the same | asked in parts (`GalleryDeleteTest`) |
| Sharing several thousand files at once closed the app | the same | SCAI says that it is too many files at once |
| The diagnostic report could be too long to share as text, which closes the app | the same | shared as a file; *Save report* added (`ReportFileTest`) |
| In split screen the picture became very small | emulator at split-screen size | tab bar at the side, scopes over a corner of the picture |
| Android 13 and later: the question about notifications covered the first screen, before it meant anything | emulator, Android 13 | asked once a camera is connected (`NotificationPermissionTest`) |
| Android 10 (11 draws video the same way, not tried): while a video played in the library, the black background vanished and the page behind showed through | emulator, Android 10 | the video layer no longer clears the window around it; SCAI has its own player with the buttons of the new design |
| An AVCHD video was stretched to the shape of the screen | reading the player's code | every video keeps its own shape |
| A burst or autofocus could keep running when the phone was turned while the button was held | reading the code of the held buttons | the release is always sent (`HeldButtonsTest`, `BurstOrderingTest`) |
| A long press on the shutter did nothing with a camera that has no burst; a long press on the record button never did anything | the same | both now act when the finger lifts (`HeldButtonsTest`) |
| With a keyboard, the tab bar did not show where the focus was, and rows and switches hardly did | keyboard check on the emulator | one clear ring for every control; its picture is measured in both appearances (`HeldButtonsTest`) |
| Shutter, autofocus and the locked screen could not be used with a keyboard, and autofocus not with a screen reader | the same | Enter, Space and the screen reader's double tap work |
| A video without a thumbnail showed two signs on top of each other | emulator, library with sample files | one sign; SCAI makes the thumbnail of a private video itself, because Android has none |
| Android 14 and later, only some photos allowed: the library said that access was refused and showed none of them | reading the code against Android's rules | the chosen files are shown, and *Choose more* adds others (`MediaAccessTest`, `LibraryUiTest`) |
| A file that arrived in the first moment after opening could be taken for a leftover of the last run and deleted while it was being written | a test that failed once in 500 runs | leftovers must be older than the start of the app (`TransferManagerTest`) |
| The notification could stay at "Files left: 1" after the last file was saved: Android drops updates that come too fast | reading the code against Android's rules | never more than three updates a second, and the last one is always shown (`NotificationPermissionTest`) |
| If Android refused the background service, SCAI would have closed | the same | the camera stays connected while SCAI is open, without the service |
| Android 10: the second line of the heading on the Connect page came out at half its size on one of four visits | emulator, Android 10; measured in a loop | the gradient is laid over the finished letters instead of being part of the text style, which Android 10's runtime compiler got wrong (`HeadingTest`) |
| Round glass buttons had dark dots along their rim, clearly visible on Android 10 in the light appearance | emulator, Android 10, picture enlarged | the shape that casts the shadow is no longer painted; the rim is measured in a test (`GlassEdgeTest`) |
| Light appearance: a video without a thumbnail showed a white play sign on a white tile | the same | the sign has dark glass behind it, on every picture |
| Android 10: the Menu key of a keyboard, pressed twice, froze the app. Android opened an empty menu window that nobody can see and that took every tap; Android 15 checks for that itself | 900 random taps and keys on the emulator | SCAI tells Android that it has no such menu (`MenuKeyTest`; the key is pressed in the emulator check) |
| Android 10: when the phone was turned while the live view ran, the picture shrank to the size of a stamp | emulator, Android 10, with the simulated camera | the page is laid out for the room it really has; the window size reported on Android 10 is one turn behind (`MonitorRoomTest`) |
| A tap on the histogram, on the rim of the tab bar or on the text of an open panel went through to the picture behind it and moved the camera's focus | following up on the random taps | glass that floats keeps the taps on it (`FloatingGlassTest`, `MonitorWithCameraTest`) |
| Held sideways, a tap on the picture beside the histogram or beside the tool buttons did nothing | the test written for the point above | only the panels and buttons take taps, the picture beside them sets the focus (`MonitorWithCameraTest`) |
| The Back gesture left SCAI from full screen and from every tab, which ended the monitoring | reading the code | Back first leaves full screen, then returns to the main page, and only from there leaves SCAI (`BackTest`) |
| The round buttons on the live view, the photo viewer and the player could hardly be seen on a bright picture (contrast about 1 : 1 on white) | emulator with the simulated camera | dark glass under every button that lies on a picture; at least 3 : 1 on white (`OnPictureTest`, `contrast.mjs`) |
| A faint square around the scope panels when their opacity was lowered | the same | the opacity goes into every stroke instead of a layer that cuts the shadow off |
| Connecting to an address where no camera answers left only a message of four seconds; after that the page looked as if nothing had been pressed | the same, while the emulator had no network | the reason stays under the address until the address is changed, and says when the phone is not on Wi-Fi (`FoundCameraTest`) |
| When the phone lost its Wi-Fi for more than half a minute, SCAI used up its six attempts and stayed disconnected after the network was back. The same happened when the camera was off for longer, as when its battery is changed | emulator with the simulated camera: Wi-Fi switched off and on | joining a network starts the attempts again at once; after the last attempt SCAI goes on looking for the camera while it is open (`ConnectionRecoveryTest`) |
| After the phone's Wi-Fi had gone, every attempt failed until SCAI was restarted, also when the camera could be reached another way: the app stayed tied to the network that no longer existed | emulator with the simulated camera: Wi-Fi switched off | SCAI lets go of a network when it is gone (`HotspotTest`) |
| A camera on the phone's own hotspot could not be found: the search ended at once with "This phone is not on Wi-Fi" | following up on the point above | SCAI looks on the hotspot too, and the Wi-Fi page says that it is on (`HotspotTest`, `FoundCameraTest`; not yet tried with a phone's real hotspot) |
| A camera on the same router that does not announce itself, or whose announcement the router does not pass on, was never found; its IP address had to be typed in | the same | when no camera announces itself, SCAI tries the addresses of the phone's own network, at most 253, for remote shooting. Only in private networks, and not while a VPN is on (`SearchAndJoinTest`, `HotspotTest`). Not verified with a camera |
| Connected by cable, a search over Wi-Fi without any Wi-Fi network put "This phone is not on Wi-Fi" in the place of the live view and the controls, although the camera was still connected | reading the code for the point above | a camera that is connected stays on the screen; the reason comes as a message (`SearchAndJoinTest`) |
| After joining the camera's own Wi-Fi, the page stayed at "Connecting" for good when no camera answered there, or when another camera was still connected by cable | the same | SCAI says that the camera did not answer, or changes over to it; *Cancel* ends an attempt (`SearchAndJoinTest`) |
| Joining the Wi-Fi of the same camera a second time did not connect: "Joining" was taken for an attempt that was already running, and the page stayed at "Connecting" | a test for the point above | connects each time (`SearchAndJoinTest`) |
| A password with accented letters, for example pasted, closed the app: Android refuses it with an exception | Android's documentation of `WifiNetworkSpecifier` against the code | SCAI says to check the password (`SearchAndJoinTest`) |
| With a VPN on, Android does not let an app choose the Wi-Fi network. The search ended without a word, and a failed connection blamed the camera's settings | Android's documentation of `VpnService` against the code | SCAI then takes the phone's normal way, which a VPN may leave open for local addresses; if that fails too, it names the VPN (`SearchAndJoinTest`; not tried with a VPN app) |
| *Try again* did nothing when the cable was unplugged, when access to USB was refused, or when no camera had been chosen yet | reading the code for the point above | it asks for access again, or goes to the search (`ConnectionRecoveryTest`, `FoundCameraTest`) |
| *Stop reconnecting*, pressed in the middle of an attempt, waited until the camera's answer or the end of the attempt | the same | SCAI stops at once, and an answer that comes later does not connect it (`ConnectionRecoveryTest`) |
| After a failed connection Live View only said "No camera connected". A phone without Wi-Fi was told that remote shooting is off on the camera | the same | Live View gives the reason and *Try again*; without Wi-Fi the reason is the phone, also after the last of several attempts (`FoundCameraTest`, `ConnectionPolicyTest`) |
| A camera without a model name was listed under an English name in the Vietnamese app | the same emulator check | the name is a text like any other (`FoundCameraTest`) |
| A new FX30 sends the phone a small 2M copy of the JPEG only, never the RAW file. SCAI saved that copy and called it the original | reading Sony's list of default settings against the code | SCAI sets *Save Image Size* and *RAW+J Save Image* on the camera to the user's choice, says so, and marks a small copy as one when the camera refuses (`OriginalFilesTest`). Not verified on a camera |
| SCAI let go of the camera's shutter at once. A camera set to focus priority takes no photo when the button comes up before it has focused | comparing with libgphoto2 and with SCAI's own Bluetooth remote, which waits | the shutter stays pressed until the camera reports focus or a photo arrives, at most 2 s; without focus SCAI says so (`ShutterHoldTest`). Not verified on a camera |
| With *Camera card only*, every photo taken with SCAI ended in 35 seconds of waiting and a wrong hint | reading the code for the point above | SCAI does not wait for a photo that cannot come, and says once where to change it (`ShutterHoldTest`) |
| Disconnecting in the middle of a burst could leave the shutter pressed on the camera | the same | SCAI lets go of it before it closes the connection (`ShutterHoldTest`) |
| The Wi-Fi steps in the app left out *Wi-Fi Connect*, which is off on a new FX30 | the same | the step is there |
| Android's own per-app language list did not offer SCAI's languages | lint (a file nothing referred to) | `localeConfig` is now named in the manifest |

## 7. Not verified

- Connection, live view, control, shooting and file transfer with a real FX30 or any other real camera.
- The frame rate on a real phone. The numbers in section 5 come from a computer.
- Heat, battery use and very long sessions on a phone.
- Brand-specific Android changes (Samsung, Xiaomi, Oppo and others). The emulators run plain Android.
- The look and speed of the glass on a real graphics chip. The emulators draw in software.

How to repeat the emulator check: `docs/RELEASE.md`, step 3.
