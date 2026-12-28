# Frames for videos

The frames of [PHOTO_FRAMES.md](PHOTO_FRAMES.md) also go around videos: the chosen frame, its settings and the camera's details are the same,
and the video moves inside it. The recording is only read; SCAI writes a new MP4 file `<name>_SCAI.mp4` into *Movies/SCAI* or the folder set
for transferred files.

## Does the quality suffer?

A frame becomes part of the picture, so **every picture has to be encoded once more**. No program avoids this: copying a video without
encoding works only while nothing in the picture changes (Adobe on
[smart rendering](https://helpx.adobe.com/premiere/desktop/render-and-export/render-sequences-for-playback/smart-rendering-supported-formats.html):
“Smart rendering works only when source codec, frame size, frame rate, and bit rate match export settings exactly”;
[LosslessCut](https://github.com/mifi/lossless-cut) counts overlays among the operations that need encoding). What SCAI does to keep the loss small:

- the video keeps every pixel: a frame with a border makes the picture larger instead of the video smaller, as long as the phone can write
  that size;
- the bitrate of the recording is used again, up to what the phone's encoder can do;
- frame rate and the time of every picture stay as they are;
- the sound is copied bit by bit where possible;
- colours are carried with 10 bits where the phone can (see [below](#ten-bits-for-s-log3)).

What cannot be kept is written into the dialog before saving. If the phone then refuses something on the way (another format, 8 bits instead of 10,
SDR instead of HDR, not All-Intra, clearly less bitrate than allowed), the dialog of the finished file says so. Everything it shows is read from that file.

## Two ways of saving

| | Straight (Xuất thẳng) | Compress (Nén) |
|---|---|---|
| Size | as recorded plus the border | as recorded, 4K, 1440p, 1080p or 720p; never enlarged |
| Format | as recorded; H.265 instead of H.264 when that keeps more (size, bitrate or 10 bits) | H.265 or H.264, chosen; H.264 all the same when the phone writes H.265 only in a much smaller size |
| Bitrate | as recorded | chosen with a slider or typed in Mbps; a recommendation; the size of the file is shown while choosing |
| Frame rate | as recorded | 1 fps up to that of the recording, chosen with a slider, chips or typed. More would only repeat pictures |
| All-Intra | stays when the phone reaches the bitrate, with constant bitrate | no |
| Sound | copied | copied; uncompressed stereo becomes AAC with 256 kbps |
| Camera data | copied (switch) | copied (switch) |

Frame rates of the 1000/1001 family stay in it: 24 from a video with 59.94 fps means 23.976.

The recommended bitrates follow what other apps use for the same purpose, for example
[Pixflow's overview](https://pixflow.net/blog/android-video-export-quality/); H.265 gets about a third less than H.264. The way of choosing (bitrate as a
number, frame rate, resolution) was compared with DJI Mimo (its export page in [a photographer's guide](https://note.com/kawases/n/nc62d003c0485): 720p to 4K,
frame rate, bitrate from “lower” over “recommended” to “higher”, 10 bits as a switch, the expected size), with
[CapCut](https://www.capcut.com/help/video-quality-change-after-exporting),
[Premiere Elements](https://helpx.adobe.com/premiere-elements/using/export-settings.html) and
[Blackmagic Camera](https://www.blackmagicdesign.com/products/blackmagiccamera/techspecs).

### Colours

From red, green and blue an encoder works out brightness and two colours by a rule, and the file names the rule: BT.709 for HD and everything after it,
BT.601 for older video. SCAI asks for BT.709. Android 10's own software encoder uses BT.601 all the same and still notes BT.709, which turned a green of
216 into 182 in every player. So before SCAI's own decoder hands over the first picture, the phone's encoder gets three green pictures, SCAI reads the
numbers back, and if they follow BT.601 the file says BT.601 (`EncoderColours`). A second try makes sure that this mark does not change how the encoder
counts; if it takes longer than 20 seconds, the first one decides. When the phone's decoder reads the video nothing is changed: in the
same emulator it errs in the same way, and both cancel each other out. Whether any real phone has this fault is not known; no report was found.

### Camera data

Sony writes the camera, the lens and the settings of every picture (ISO, shutter, aperture, white balance, focal length…) into the file: a
description (`NonRealTimeMeta`) and a track of its own (`rtmd`). With *Keep camera data* both go into the new file unchanged, except the place of
recording, which is left out. Editing programs that read them from the recording can read them from the new file as well. The structure was worked out
with the help of [ExifTool](https://github.com/exiftool/exiftool) and [telemetry-parser](https://github.com/AdrianEddy/telemetry-parser).
What frames print on a video (ISO, shutter, f-number) comes from the same track.

With another frame rate chosen the camera track stays as long as the video, but it no longer has one entry for each picture.

## Which videos

| Recording | Read by | |
|---|---|---|
| H.264 8 bits (XAVC S 4:2:0) | the phone | |
| H.265 8 and 10 bits 4:2:0 (XAVC HS 4:2:0) | the phone | 10 bits: SCAI's own decoder when the phone has none |
| H.264 and H.265 4:2:2 10 bits (XAVC S, XAVC HS 4:2:2) | SCAI's own decoder | slower; most phones cannot read these |
| H.264 High 4:2:2 Intra (XAVC S-I, All-Intra up to 600 Mbps) | SCAI's own decoder | slower |
| ProRes 422 and 4444 in MOV | SCAI's own decoder | slower |
| RAW (ProRes RAW, BRAW, X-OCN, REDCODE) | not | the dialog says so. Sony's α and FX cameras send RAW only over HDMI to a recorder |
| MXF (XAVC-I and -L of FX6, FX9, VENICE) | not yet | |

SCAI's own decoder is [FFmpeg](https://ffmpeg.org) 8.1.4, only its parts for H.264, H.265 and ProRes, under the LGPL 2.1 or later; built by
`tools/ffmpeg/build.sh` from the release archive (SHA-256 `8155bdaf6640bfcec206d543a152832d1737a225eb64edf7d9e4f912f0f04bac`, signature checked) and
included as separate files that can be replaced. Android's own software decoder for H.264 refuses more than 8 bits
([libavc](https://github.com/ittiam-systems/libavc)). Sony says about these formats: “The playback environment for [4:2:2 10 bit] is limited.”
([help guide of the FX30](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000868278.html)).

While a frame is being chosen, such a video is shown as a still picture; it can be saved, but not played inside the frame. A video that is playing in
its frame stops, sound included, as soon as another app comes to the front.

The still picture of the other videos comes from Android's frame reader. It has none when the phone has no decoder for the video, and gives up on a
busy phone. Then SCAI's decoder reads the picture, in the editor and in the library. Which decoder reads the whole video is decided by Android's list
of decoders, not by that one picture: Android's own software decoder for H.265, for example, lists only 8 bits.

## Ten bits for S-Log3

S-Log3 needs 10 bits, or smooth skies show steps when the picture is graded. Phones write H.265 with 10 bits, H.264 only with 8. So a 10-bit video
is saved as H.265 with 10 bits when the phone's encoder offers it (Android 13 or later and an encoder that lists the colour format
RGBA 10/10/10/2 and the profile Main 10); an H.264 recording changes to H.265 for that. Otherwise the file has 8 bits, and SCAI says so.

Phones write 4:2:0. Colour resolution of 4:2:2 recordings is halved in height, and SCAI says so.

**For grading, the original recording stays the better source.** The framed video is meant to be shown.

HLG and PQ videos stay HDR when the phone can read and write them; otherwise the light is mapped to a normal screen, with a note.

## How it is made

`MovieExporter` uses Android's [Media3 Transformer](https://developer.android.com/media/media3/transformer/supported-formats) 1.11.2 with parts of SCAI's
own: the decoder (`SoftCodec`, `SoftDecoder`), the drawing of the frame (`MovieEffect`, `MovieGl`), the choice of the encoder (`MoviePlan`,
`Encoders`) and the camera data (`CameraData`). Before the file appears in the library, SCAI reads one picture back from it and compares it with the
preview; a file that differs too much is thrown away and another way is tried (another encoder, SCAI's own decoder, 8 bits). Saving runs as a
service in the foreground (`MovieService`) with a notification: it goes on while another app is on the screen, and can be stopped. Android 13 and
later ask about notifications when the first camera is connected or the first framed video is being saved. Without them the saving goes on just
the same, only unseen.

## Limits

- MXF and RAW recordings cannot be read.
- Interlaced recordings (AVCHD 1080i) show combs on movement, as in every progressive file made from them without a special filter.
- The speed depends on the phone. Formats that need SCAI's own decoder are read by the processor.
- **NOT VERIFIED on a real phone and with recordings of a real camera.** Checked were files made with FFmpeg in the same formats:
  - The decoder gives exactly the numbers that FFmpeg's own program gives (H.264 4:2:0 and 4:2:2 10-bit All-Intra, H.265 4:2:0 and 4:2:2 10-bit,
    ProRes 422 HQ).
  - The same is true for its code for ARM processors, 64 and 32 bits, which phones have. It ran in an emulated processor (qemu 8.2.2).
  - Whole exports ran in Android 15 in an emulator: both ways of saving, H.264 and H.265, All-Intra, HLG, ProRes, upright videos, 12 and
    24 pictures per second, sound copied and encoded. The encoders there are software and reach only small sizes.
  - The release file of SCAI itself, used by its own buttons, saves both ways on Android 10 and 15: an H.264 video as *Compress*, and an H.264
    4:2:2 10-bit All-Intra video with uncompressed sound as "Straight" while another app is in front. The background service ran until the file
    was complete, its notification then said so, and the original video stayed as it was. This check found two faults that the tests on the
    computer cannot see; both are corrected: on Android 10 and 11 nothing could be saved, and from Android 15 the background service was refused.
