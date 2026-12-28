# Phase 17.5 — Next-phase handoff

## 1. State

- Version 0.6.5-beta (versionCode 13), branch `claude/admiring-franklin-822ujj`.
- New in 17.5: AVCHD playback, basic ARW decode, named Sony settings, log-aware false colour, decoder report.
- Hardware results: **none**. Every physical result is NOT VERIFIED.
- Phase 18 has **not** been started.

## 2. Hardware session

Run `PHASE_17_5_HARDWARE_VALIDATION_PLAN.md` steps 1–13 together with the Phase 15–17 handoff steps 1–25.
Send back the `p175-stepN` exports, the step 10 code list and, if possible, one ARW of each compression type.

## 3. Proposed Phase 18 options

| Option | Scope | Needs |
|---|---|---|
| **A (recommended)** | Tune from the FX30 exports: live-view fps cause, name video codes, fix any RAW/lens mismatch, GPU path if the phone is the limit | Hardware session |
| B | Release preparation without hardware (release notes, privacy text, final UI text pass) | Nothing |
| C | FFmpeg integration for MXF/ProRes (NDK, LGPL compliance) | Your decision on size and licence |
| D | Implement Sony Camera Remote Command (S-Log, Cine EI, Base ISO, S&Q, AEL) | Sony documentation (§4.2) |

## 4. Actions only you can take

1. **Hardware session** (§2).
2. **Sony documentation.** On https://support.d-imaging.sony.co.jp/app/cameraremotecommand/en/index.html and
   https://support.d-imaging.sony.co.jp/app/sdk/en/index.html, follow the application/download steps with your
   own account. I cannot register or accept a licence for you. Note: the SDK licence forbids modifying or
   disassembling its binaries, so only the *command documentation* would be used, not the SDK library.
3. **Signing key.** The release keystore exists only in this cloud session. Open a session with your computer
   attached so the file can be copied there; the password must not be pasted into chat.
4. **FFmpeg decision** (option C), if you want MXF/ProRes playback.
5. Optional: allow www.reddigitalcinema.com and lens-maker hosts in the "scai" environment.

## 5. Files to read first

- `PHASE_17_5_MASTER_REMEDIATION_REPORT.md`
- `PHASE_17_5_KNOWN_LIMITATIONS.md`
- `PHASE_17_5_HARDWARE_VALIDATION_PLAN.md`
