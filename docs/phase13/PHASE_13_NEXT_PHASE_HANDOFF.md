# Phase 13 — Next-phase handoff

Branch `claude/admiring-franklin-822ujj`, version 0.6.0-beta (8). **Phase 14 has not been started.**

## 1. State

- Phases 05–13 are implemented and tested in software. Nothing is verified on hardware.
- Open software decisions are closed in the [decision log](PHASE_13_AUTONOMOUS_DECISION_LOG.md). What remains is blocked by hardware evidence, by gated Sony documentation, or by the user.

## 2. Needed from the user

1. **Hardware session** following the [consolidated plan](PHASE_13_HARDWARE_VERIFICATION_PLAN.md). This is the single highest-value next step: it answers K-LV (4 fps), P13-K1 (magnifier), P10-K1/K3 (log and range), the code mapping (B6) and the phone performance (C6).
2. **Release keystore (D14).** The signing key exists only in this cloud session's temporary storage. If you want future builds to install over 0.6.0 without uninstalling, the keystore must be copied somewhere you control. Claude must not paste credentials into chat or commit them. Options:
   - (a) Ask in a session with your own computer attached, so the file can be copied there directly.
   - (b) Accept that a future rebuild uses a new key, which means uninstalling once.
3. **Sony SDK / Command documents (D12).** Optional; only you can apply. They would unblock Cine EI, gamma and the raw-code tables if libgphoto2 never documents them.

## 3. Candidate Phase 14 scope (choose one; nothing started)

| Option | Content | Depends on |
|---|---|---|
| A. Evidence-driven tuning (recommended after the hardware session) | Map raw codes; tune the busy/refresh constants; GPU path if the phone loses more than 20 %; magnifier readback if the FX30 lists 0xD254; flip D-2 if the ARW preview is over-rotated | Session exports |
| B. Release hardening without hardware | Text fixes K-1/K-6/K-7; README / KNOWN_LIMITATIONS / TESTING refresh for 0.6.0 (Phase 04 contradiction list X1–X15); compatibility-dialog screenshot test (K-5) | Nothing |
| C. GPU path prototype behind a setting (off by default) | AGSL zebra/peaking/LUT on API 33+, CPU fallback | Phone to validate; risky without it |

## 4. Rules carried forward

Inspect before changing; no invented commands, values or measurements; capability-gate every
camera feature; label evidence (DOC-SONY / DOC-3P / CODE / TEST / SIM / HW); never delete user data
without confirmation; stop after each phase and wait for approval.
