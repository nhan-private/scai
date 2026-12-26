# Sony protocol levels 2.00 and 3.00

Until 0.7.2 SCAI asked every camera for Sony's PTP extension in version 2.00. Newer cameras answer that with a small part of their
settings. SCAI now asks for 3.00 first and falls back to 2.00. **NOT VERIFIED with a real camera**: everything below comes from the source
and the camera recordings of libgphoto2 (LGPL-2.1, commit `22a5123`, `camlibs/ptp2/`), read as facts; no code was copied.

Sony's own protocol documents are given to corporate customers only and were not used.

## Why it matters

| Camera | 2.00 | 3.00 |
|---|---|---|
| α7 IV | 36 properties | no recording |
| α6700 | 36 | no recording |
| α7C II | 37 | no recording |
| α7S III | – | 320 properties and 47 controls |
| α7 V | – | 404 |
| α1 II | – | 509 |

The FX30 is of the generation of the α7 IV. There is no recording of an FX30, so what it reports is unknown; the table shows why SCAI could
see so little on cameras of that age. libgphoto2 describes 2.00 as “for models earlier than 2020” and 3.00 as “for 2020 models or later”
and quotes Sony's notice that the older commands may stop working on some models from 2027.

## The handshake

1. `SDIOConnect` 1, then 2 (operation 0x9201).
2. `GetExtDeviceInfo` (0x9202) with `0x12C` (300) and a second parameter 1. The answer starts with the version (u16), then the
   number of properties (u32) and their codes (u16 each), then the same for the controls. While the list is empty the request is repeated
   up to 20 times.
3. A camera that answers with 300 is used in 3.00. Any other answer, or a refusal, means 2.00: the request is repeated with `0xC8`.
4. `SDIOConnect` 3. In 3.00 follows priority `0xD25A` = 1 when the person chose the phone (or picks a mode).

Settings → Connection → *Newest Sony protocol* switches back to 2.00 for the next connection.

## Differences that SCAI handles

| | 2.00 | 3.00 |
|---|---|---|
| Value lists of a property | one list | **first** list = what can be set now, **second** = every value the camera knows |
| State of a property | read-only or writable | 0 not in effect, 1 can be set, 2 only shown |
| Aperture, shutter speed, ISO | step up or down (0x9207); ISO and shutter speed may jump, aperture and exposure compensation move one step | the value itself |
| Exposure mode `0x500E` | 16 bit | 32 bit: group × 65536 + number |
| Focus magnifier | on, off | `0xD254`, 64 bit: ratio × 10 in the upper half, then x and y (16 bit each), x ≤ 639, y ≤ 479 |
| Touch position | – | `0xD2DC` through 0x9207 |
| First photo | at once | not before 3000 ms after the handshake; SCAI waits |

Live view uses the same object in both. *InvalidObjectHandle* means that no new picture is ready (next try after 50 ms), *AccessDenied* that
the camera is busy (20 ms).

## Names worked out by comparison

The recordings hold numbers without names. A name was only given when the list of numbers of a camera matches the list in that camera's
Help Guide one to one, in order and number. They are **inferred, not documented**, and NOT VERIFIED with a camera.

| Property | Meaning | Matched against |
|---|---|---|
| `0xD241` | Movie file format: 8 XAVC S 4K, 9 XAVC S HD, 10 XAVC HS 8K, 11 XAVC HS 4K, 14 XAVC S-I 4K, 15 XAVC S-I HD | [α7S III](https://helpguide.sony.net/ilc/2410/v1/en/contents/0412B_file_format.html), [α7 V](https://helpguide.sony.net/ilc/2540/v1/en/contents/0412B_file_format.html), [α1 II](https://helpguide.sony.net/ilc/2440/v1/en/contents/0412B_file_format.html) |
| `0xD23F` | Picture Profile: 0 off, n = PPn | [α1 II](https://helpguide.sony.net/ilc/2440/v1/en/contents/0412D_picture_profile.html) |
| `0xD22C` | Focus area | [α1 II](https://helpguide.sony.net/ilc/2440/v1/en/contents/0405C_autofocus_area.html) |
| `0xD0FA` | Creative Look: 1 ST … 10 SE, 257–262 Custom Look 1–6 | [α1 II](https://helpguide.sony.net/ilc/2440/v1/en/contents/0411B_creative_look.html), [FX30](https://helpguide.sony.net/ilc/2220/v1/en/contents/TP1000868281.html) |
| `0xD0FB`–`0xD102` | Details of the Creative Look | same pages |

Without a safe match, SCAI shows the number: `0xD1B6`, `0xD1B7`, `0xD16A`–`0xD16D`, `0xD0CC` are listed as “Unexplained values” in the
complete list of settings, and unknown values appear as “Code …”.

## What to check first on a real camera

1. Diagnostics → the line with the protocol level: it should say 3.00 on an FX30.
2. ISO, shutter speed and aperture reach the value that was tapped.
3. Live view keeps its speed while the settings are read.
4. If something is wrong: turn *Newest Sony protocol* off, connect again, and compare.
