# 09 · Next-phase handoff

Written 2026-12-05. Branch `claude/admiring-franklin-822ujj`. Last code change: `bfe3623` (0.5.2-beta). Commits since then are docs and test-only benchmarks.

> **Phase 04 — Final Architecture Design has NOT been started and is NOT approved.** Do not start it, and do not change application code, until the user approves in writing.

## 1. Status

| Phase | Content | State |
|---|---|---|
| 01 Build-out | STEP 0–10: audit → APK 0.5.0-beta | Done (`5826b40` … `97117a0`) |
| 02 Research & validation | Sony ecosystem, compatibility matrix, lenses, Android, gap analysis, validation, correction plan | Done (`0bdc09a`, `a8a43d8`) |
| — | Correction-plan Phase 1: read-only diagnostics (0.5.1-beta) | Done (`9a00982`) |
| — | Motion pass (0.5.2-beta), user-requested | Done (`bfe3623`) |
| 03 Live-view research | FPS diagnosis, multi-model, next-generation architecture research | Done (`0e9c772`, `87b0c89`, `9a7512f`) |
| — | Research consolidation (this package) | Done |
| **04 Final architecture design** | – | **Not started; not approved** |

## 2. Done vs not done

**Done (VERIFIED in the repo):**
- A complete Android app: 0.5.2-beta, signed release APK, 256 tests (255 pass, 1 skipped), lint 0 errors.
- Diagnostics able to answer the live-view question.
- Live-view mechanisms reproduced on a simulator: E7 (250 ms retry → 4.0 fps), E4/E5 (lock contention), F3/F8 (busy/unpaced loop).
- A recommended direction (Architecture B, starting with A, with C optional) and the roadmap L0–L6.

**Not done:**
- No test on any real camera or physical phone.
- No FX30 diagnostics export received.
- Root cause of ~4 fps unconfirmed.
- No live-view code fixes applied: E1–E14, L1–L6 and Correction Plan Phases 2–11 are all unapproved.
- No Access Authen. (SSH).
- No lens identity.
- Monitor+ comparison not run.
- The outdated original docs (X1–X4, X9 in [08 §4](08_UNRESOLVED_QUESTIONS_AND_RISKS.md#4-contradictions-and-outdated-statements-in-the-originals-the-originals-were-not-edited)) were deliberately not edited.

## 3. Documents and evidence required before Phase 04

Phase 04 should not be designed on hypotheses. These inputs should exist first. Items 1–4 come from the user; 5–8 are documents to write from them.

| # | Required input | Produced by | Format / where to put it |
|---|---|---|---|
| 1 | **FX30 diagnostics export** from SCAI 0.5.1+ over USB-C Remote Shooting, with live view running 60 s. Include firmware version, phone model and Android version, cable, and camera save destination | User (hardware) | Text export → `docs/evidence/fx30_usb_<date>.txt` |
| 2 | The same export for each other affected model, and for the FX30 on Wi-Fi with Access Authen. Off (if possible) | User | `docs/evidence/<model>_<conn>_<date>.txt` |
| 3 | Monitor+ black-box measurement on the same phone, camera and cable (method: [liveview targets §3](../../liveview/LIVE_VIEW_PERFORMANCE_TARGETS.md)) | User | Table: body, firmware, connection, phone, app, fps, jitter, latency, freezes |
| 4 | Phone capability facts: Camera2 EXTERNAL present? USB 3 link (1024 B)? HDMI capture dongle available? | User (Diagnostics screen) | Included in export 1 |
| 5 | **Evidence analysis report**: map the exports to R1–R6, classify the limiting stage, confirm or reject each hypothesis | Claude, after 1–4 | `docs/research/EVIDENCE_ANALYSIS_<date>.md` |
| 6 | **User decision record**: approval or rejection of Architecture B (A first, C optional), roadmap order L1 > L2 > L3 > L5 > L4 > L6, the SDIO level change, and Sony SDK/Command applications | User | `docs/research/DECISIONS.md` |
| 7 | Optional: Sony Camera Remote Command / SDK materials if the user obtains access (gated), or the pasted pages from unreachable hosts ([08 §5](08_UNRESOLVED_QUESTIONS_AND_RISKS.md#5-sources-that-could-not-be-read)) | User | `docs/research/sony_private/` (check the licence before committing) |
| 8 | A refreshed status doc that fixes X1–X4/X9 (README, RELEASE_NOTES, KNOWN_LIMITATIONS, TESTING), only if the user approves editing originals | Claude | Edits in place |

If inputs 1–4 cannot be provided, Phase 04 can still be designed, but **every camera-dependent decision must be marked UNVERIFIED**. The only work safe without data is the code-level defects (fixed retries, busy loop, pacing, lock priority), because they are certain in code. Their real-world gain is unknown.

## 4. Recommended next steps (each needs approval)

1. User provides inputs 1–4 (no code needed; diagnostics are already in 0.5.1+).
2. Claude writes the evidence analysis (5).
3. User records decisions (6).
4. Only then: Phase 04 Final Architecture Design, starting from [liveview/SCAI_LIVE_VIEW_ARCHITECTURE_PROPOSAL](../../liveview/SCAI_LIVE_VIEW_ARCHITECTURE_PROPOSAL.md) and [CORRECTION_PLAN](../CORRECTION_PLAN.md).

## 5. Instructions for a fresh Claude session

Paste this as the first message (adapt the last line):

```
Project: SCAI (Android, Kotlin/Compose), repo nhan-private/scai, branch claude/admiring-franklin-822ujj.
Before doing anything, read in this order:
  1. docs/research/MASTER_RESEARCH_PACKAGE/09_NEXT_PHASE_HANDOFF.md
  2. docs/research/MASTER_RESEARCH_PACKAGE/00_MASTER_INDEX.md
  3. 01_PROJECT_REQUIREMENTS.md (standing rules) and 08_UNRESOLVED_QUESTIONS_AND_RISKS.md
  then only the package files relevant to the task; open originals via their links for detail.
Rules: evidence tags OFFICIAL/VERIFIED/OBSERVED/INFERRED/UNVERIFIED; no hardware has been tested;
do not redesign the UI; do not start a phase without my approval; report bugs as Critical/High/Medium/Low.
Task: <what you want now, e.g. "analyse the attached FX30 export against R1–R6">
```

**Notes for the session:**
- **Build:** Android SDK and Gradle are not preinstalled in a fresh container. Install them into the scratchpad and set `ANDROID_HOME` and `GRADLE_USER_HOME`. Full check: `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --console=plain`.
- **Signing:** release signing needs the keystore via the `SCAI_STORE_FILE`/`SCAI_KEY_ALIAS`/`SCAI_STORE_PASSWORD`/`SCAI_KEY_PASSWORD` env vars. **The keystore is not in the repo and lived only in the previous session's scratchpad.** A new session cannot produce update-compatible APKs unless the user supplies it. Never commit or print it.
- **Network:** some Sony hosts are unreachable from the cloud environment ([08 §5](08_UNRESOLVED_QUESTIONS_AND_RISKS.md#5-sources-that-could-not-be-read)). Ask the user to paste those pages instead of guessing.
- **Monitor+:** use the black-box method only. Make no claims about its internals.
- **Source references:** IDs (S/A/C/M/V/G/F/H/E/R/U/K/B/X/Q) resolve via [00 §Source ID families](00_MASTER_INDEX.md#source-id-families-the-original-source-tables-hold-full-urls).
