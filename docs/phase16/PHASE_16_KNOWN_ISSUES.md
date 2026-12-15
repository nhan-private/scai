# Phase 16 — Known issues

No open Critical or High issue.

## Fixed in Phase 16
| ID | Severity | Issue |
|---|---|---|
| P16-D1 | High | Remote API/SSDP HTTP blocked by Android cleartext policy on real phones |
| P16-D2 | Medium | Reconnect loop could undo Disconnect / camera switch |
| P16-D3 | Low | Camera serial in diagnostics export |
| P16-D4 | Low | Unbounded network replies |
| P16-D5 | Low | FileProvider roots broader than needed |
| P16-D6 | Low | No memory-pressure handling |

## Open
| ID | Severity | Issue | Plan |
|---|---|---|---|
| P16-K1 | Medium | Nothing in Phases 05–16 has run on a phone with a camera; all HW behaviour NOT VERIFIED | hardware session (handoff §2) |
| P16-K2 | Low | Remote API manual address must be an IP literal (side effect of D3) | message explains; by design |
| P16-K3 | Low | Cleartext LAN traffic can be observed by other devices on the same network | protocol limitation; camera AP mode recommended |
| P16-K5 | Low | `allowBackup=false` does not block Android 12+ device-to-device transfer of private app data (lint `DataExtractionRules`); pre-existing | fix first in Phase 17 |
| P16-K4 | Informational | No offline CVE scan of dependencies | enable Dependabot |
| P15-K8 | Low | `phase10LutLibraryDialog` Robolectric test ignored (AppNotIdleException, environment) | re-check on next Robolectric/Compose update; manual check on phone |
| P15-K1…K7 | see Phase 15 | carried over unchanged | — |
| P14 / P13 items | see earlier phases | "all tools + LUT" near 30 fps limit on host; video codes shown as raw "Code 0x…"; signing key only in the cloud session | unchanged |
