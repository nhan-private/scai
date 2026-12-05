# Sony multi-camera protocol matrix

Labels/sources: [README.md](README.md). **No body has been tested with SCAI.** "Declared" = SCAI's
`CameraDatabase` (itself unverified, per its own header). Per-model Sony support lists for the legacy
Remote API (S8) and the corporate PTP reference (S2) could not be read in full.

## By generation

| Generation (SCAI `CameraDatabase`) | Typical bodies | Live-view technologies available | Control path | SDIO / API version | Live-view evidence | Adapter SCAI needs |
|---|---|---|---|---|---|---|
| Legacy (5 entries) | early compacts | none usable | – | – | – | none (MTP only) |
| **Remote API era** 2013–2016 (39) | a6000, a5100, NEX-6/5T, QX, RX100 III/IV, AS | Remote API push (Wi-Fi); some also USB PC Remote with relative settings | JSON-RPC / PTP | Remote API 1.x | a6000 ~25 fps Remote API [COMM C7]; sizes model-dependent [SNIP C8] | `RemoteApiPush` (exists); USB PTP pull for bodies that have PC Remote |
| **PC Remote era** 2016–2020 (19) | a7 III, a7R III, a9, a6300/6400/6500/6600, RX100 VI/VII | USB PTP pull; Remote API via in-camera app on some; no USB Streaming (generally) | PTP SDIO | ~200 ("PTP 2") ([HYP] per C3/C6) | a6300 10–15 fps pull, ~85–90 ms floor [COMM C6]; A7S ~10 Hz [SNIP C10] | `PtpPull` (exists, needs fixes) |
| **Creators' era** 2020+ (19) | FX30, FX3, a7 IV, a7S III, a1, ZV-E10/E1, a6700, a7C II | USB PTP pull; **PTP-IP Wi-Fi with Access Authen. (SSH)**; **USB Streaming (UVC)**; HDMI | PTP SDIO, PTP-IP | "PTP 3" (300) on FX30/a6700 [COMM C3]; SCAI handshakes at 0xC8 (200) | **None measured**; Monitor+ reportedly 30 fps via undocumented SDIO stream [COMM C6, HYP] | `PtpPull` + profile; `UvcSource`; PTP-IP+SSH (not built) |
| Cinema Line | FX30, FX3/FX3A, FX6, FX2 | as Creators' era; FX30/FX3 listed in Remote SDK, Remote Command, Monitor & Control [OFF S1, S2, S5] | as above | as above | none measured | as above |

## Named models with any evidence

| Model | Evidence | Path | What is known about live view |
|---|---|---|---|
| ILME-FX30 | [OFF] S1, S2, S3a–d, S5; [SNIP] C9 Monitor+ Wi-Fi list | USB PTP, PTP-IP, USB Streaming, HDMI | USB Streaming formats [OFF S3d]; PTP live view size/rate **unknown**; user reports ~4 fps in SCAI (not measured by us) |
| ILCE-6300 | [COMM] C6 | USB PTP pull | 1024×680, 105–132 KB, 10–15 fps, Imaging Edge ~10 fps; do not send 0x9205 to it (stalls bulk OUT, per C6) |
| ILCE-6000 | [COMM] C7 | Remote API Wi-Fi | ~25 fps, ~5 ms frame age |
| ILCE-7S | [SNIP] C10 | libgphoto2 PTP | ~10 Hz preview |
| ILCE-6700 + Galaxy S24 Ultra | [SNIP] C9 review | Monitor+ USB-C | Preview "occasionally freezes for several seconds" |
| a7 III, a7R III, a6100–a6600 | [SNIP] C9 | Monitor+ wired | No rate given |

## Per-camera behaviour SCAI must not assume to be uniform

| Behaviour | Varies by | Current SCAI | Required |
|---|---|---|---|
| Live-view frame period | model, scene exposure (C6), continuous shooting (S10) | not measured per connection | measure; pace to it |
| Reply when no new frame | model ([HYP]) | fixed 60 ms (Busy) / 250 ms (other) retry | classify and adapt (see design doc) |
| GetObjectInfo before GetObject | Sony's own client does it [COMM C6] | not sent | probe both orders per camera ([HYP] whether required) |
| Live-view readiness (0xD221) | model | read for diagnostics only | gate start on it once values are known |
| Live-view quality (0xD26A) | model | read only | adopt per camera once values/effect are measured |
| Property-table cost (0x9209) | model (C6: a6300 status container 1252 B) | 700 ms poll for all | event-driven, adaptive |
| Unsafe operations | model (C6: 0x9205 stalls a6300) | SCAI uses `SonySetControlDeviceA` (0x9205) for settings | per-model deny list from evidence |
| SDIO protocol level | model (200 vs 300) | host sends 200 | negotiate per camera; 2027 PTP 2 risk [OFF S2] |
| Remote API size | model [SNIP C8] | always `"L"` | measure; fall back to default size |
| Wi-Fi auth | Creators' era (SSH) [OFF V6] | none | separate project |
