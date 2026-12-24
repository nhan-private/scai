# Phase 11 next-phase handoff

**Phase 11 stops here. Phase 12 has not been started and waits for your approval.**

Branch: `claude/admiring-franklin-822ujj`. The build and commit are recorded in `PHASE_11_BUILD_REPORT.md`.

## 1. State at hand-off

| Area | State |
|---|---|
| Photo workflow | Workflow card (modes from the camera, photo/video indicator), Phase 07 controls, colour card, presets, strip layout, support list |
| Video workflow | Same, with movie / S&Q / HFR modes and the Phase 08 recording card |
| Cinema features | Classified per camera. Cine EI, base ISO, gamma, project frame rate and S&Q frame rate are **Unsupported** (no known codes); picture profile and record settings are **Partial** (raw codes) |
| Presets | Save / review / apply (verified per value) / rename / delete, persisted on the phone. No built-in presets |
| Hardware | **Nothing verified on any camera or phone** |

## 2. FX30 test session for Phase 11 (about 30 minutes)

Do this after (or together with) the Phase 06–10 sessions. Connect the FX30 over USB in "PC Remote" mode, then export diagnostics from Connect → Info.

| # | Step | Expected | Record |
|---|---|---|---|
| 1 | Control → Photo, read the workflow card | Mode pill shows the camera's mode; photo modes listed | Which modes are listed; is the mode changeable (FX30 mode dial)? |
| 2 | Turn the camera to movie mode, then open Control → Video | Pill turns green in Video; movie / S&Q modes listed | Same |
| 3 | Open **Support** | Table as in the cinema matrix | Screenshot |
| 4 | Save a video preset, change ISO, WB and the picture profile on the **camera body**, then open the preset | Plan shows "Will be sent" for those three | Screenshot |
| 5 | Apply | "Applied: the camera confirmed every setting", and the camera shows the saved values | Result screen |
| 6 | Start recording on the camera, then try to apply | Blocked: "The camera is recording…" | |
| 7 | Unplug during an apply | Remaining items skipped or failed; nothing claims success | |
| 8 | Strip → remove and reorder settings, return to Monitor | Strip follows the layout; Reset restores it | |
| 9 | Export diagnostics | Contains "--- workflow (Phase 11) ---" and "Presets:" | Send the file |
| 10 | Mapping: change Picture Profile PP1→PP8, then a record setting (e.g. 4K 25p → 4K 50p) on the camera, exporting diagnostics after each | Shows which raw codes correspond to which menu entries | Send the exports |

Step 10 also answers whether the FX30 reports any property for Cine EI / base ISO / S&Q frame rate. Unknown codes appear in the "Properties (n)" list.

## 3. Proposed Phase 12 candidates (for you to choose)

1. **Hardware verification pass:** run the FX30 sessions from Phases 06–11 and move items from NOT VERIFIED to verified or failed.
2. **Name raw codes** (picture profile, record setting, file format), and add cinema properties **only if** the FX30 exports show their codes.
3. Phase 08 option B (note explaining live-view pauses during transfer). Still waiting for your decision.
4. GPU path for monitoring, scopes and LUT (Phase 09/10 handoff), to be validated on your phone.

## 4. Decisions waiting for you

- Approve Phase 11 (and confirm Phases 09 and 10, which were taken as approved when the next brief arrived).
- Phase 08 option B: yes or no.
- The Phase 12 scope.
