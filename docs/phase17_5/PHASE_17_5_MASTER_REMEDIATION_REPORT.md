# Phase 17.5 — Master remediation report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

Starting point: Phase 17 release-readiness matrix (`docs/phase17/PHASE_17_RELEASE_READINESS_MATRIX.md`),
checked against the source code at commit `068eac9`. Result: 0.6.5-beta (13). Source IDs refer to
`PHASE_17_5_OFFICIAL_DOCUMENTATION_INDEX.md`; decisions to `PHASE_17_5_IMPLEMENTATION_DECISION_LOG.md`.

**Limitation types:** T = technical, P = protocol, H = hardware, L = licensing, M = missing implementation.

## 1. Master inventory

| # | Item | Phase 17 status (checked in source) | Missing | Type | Research / sources | Solution | Done in 17.5 | Tests | Hardware | Remaining limitation |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Hardware verification of everything | No HW results | All physical results | H | — | Hardware plan | Plan extended (13 steps) | — | NOT VERIFIED | Release blocker |
| 2 | Official Sony library on Android | libgphoto2-style PTP | Documented commands | P, L | S1, S2, S3 | Camera Remote Command (wire protocol) | Researched; application is your action | — | — | Needs S3 |
| 3 | Settings shown as "Code 0x…" (shutter type, IS, etc.) | Raw codes | Value names | P | O1 config.c | Name from libgphoto2 tables | **Yes**, 11 properties | `SonyNamedValuesTest` | NOT VERIFIED | FX30 may differ |
| 4 | Picture Profile / recording setting / file format names | Raw codes | Names | P, H | O1 (none), S1 (none) | FX30 export + menu | No (needs step 10) | — | NOT VERIFIED | Raw codes |
| 5 | S-Log / S-Cinetone / Cine EI / Base ISO / S&Q rate control | Unsupported | Property codes | P | O1, S1, S3 | S3 | No | — | — | UNSUPPORTED until S3 |
| 6 | AEL | Unsupported | Safe semantics | P | O1 (declared, never sent) | Deferred | No (D17.5-4) | — | — | Use camera button |
| 7 | False colour on S-Log3 signal | Rec.709 bands on log codes (bug) | Scene-referred zones | M | R1, O4 | ARRI method on Sony curve | **Yes** | `LogFalseColorTest` | NOT VERIFIED | No yellow/blue for log |
| 8 | RAW: embedded preview only | Preview only | Real decode | M | O2, O3 | Own ARW decoder | **Yes** (uncompressed, cRAW) | `ArwDecoderTest` | NOT VERIFIED | LJ92/tiled refused; uncalibrated colour |
| 9 | AVCHD (.MTS) playback | Unsupported | Container | T | A1, A2 | 192→188 repack | **Yes** | `M2tsDataSourceTest` | NOT VERIFIED | Phone decoder dependent |
| 10 | MXF / ProRes / R3D / BRAW | Unsupported | Demuxer/decoder | T, L | A1, O5, O6, B1, D1 | FFmpeg (LGPL, NDK) | Message only (D17.5-6) | — | — | List-only |
| 11 | HEVC 10-bit / 4:2:2 / HEIF support unknown per phone | Unknown | Facts per phone | H | A1, A3 | Decoder report | **Yes** | `DecoderSupportTest` | NOT VERIFIED | — |
| 12 | GPU processing | Not implemented | GLES path | H | A6 | Opt-in GLES 3.0 + CPU fallback | No (D17.5-5) | — | — | CPU only |
| 13 | Live lens name | From EXIF only | 0x9223 parser | P | O1 (name only) | EXIF after transfer | No (D17.5-13) | — | — | — |
| 14 | Third-party lens metadata | Not verified | Per-lens evidence | H | Lens sites blocked | EXIF; per-lens test | Plan step 8 | — | NOT VERIFIED | — |
| 15 | Monitor+ comparison | Blocked | Hardware | H | — | Phase 14 procedure | No | — | — | — |
| 16 | Signing key only in this session | Risk | Copy to your machine | External | — | Handoff §4 | No | — | — | High (operational) |
| 17 | Future PTP 2 deprecation (2027) | Unknown before | — | P | S3 notice | Move to S3 commands | Recorded | — | — | Medium (future) |

## 2. Honest readiness assessment

- **Software:** the app builds, signs and passes its test suite (see build/test reports). Phase 17.5 adds real
  features — AVCHD playback, a real (basic) RAW decode, named camera settings, correct log false colour and a
  phone decoder report — without new libraries or permissions.
- **Not ready for release:** nothing has been run against a real camera or phone. The ~4 fps FX30 report is still
  unexplained. That is the single largest risk and can only be closed by the hardware session.
- **Feature gaps that research could not close here:** cinema settings control (needs Sony's command reference),
  video setting names (needs an FX30 export), MXF/ProRes (needs an FFmpeg decision), GPU (needs a phone).

## 3. Prioritised list of tasks needing you

1. **FX30 hardware session** (hardware plan + Phase 15–17 steps). Unblocks: live-view fps cause, every
   NOT VERIFIED item, video code names.
2. **Copy the signing key to your computer** (handoff §4). Without it, future updates need an uninstall.
3. **Apply for Sony Camera Remote Command / Camera Remote SDK** documentation (S3, S1). Unblocks: S-Log, Cine EI,
   Base ISO, S&Q, AEL; protects against the 2027 PTP 2 change.
4. **Decide on FFmpeg** for MXF/ProRes (LGPL obligations, ~10–20 MB per ABI).
5. Optional: allow reddigitalcinema.com and lens-maker sites in the environment for further research.
