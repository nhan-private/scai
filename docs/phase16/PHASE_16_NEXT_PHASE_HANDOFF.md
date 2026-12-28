# Phase 16 — Next phase handoff

## 1. State
SCAI 0.6.3-beta (11). Security/reliability fixes P16-D1…D6 implemented with tests. Phase 17 (full QA) is
the next brief and was authorized by the user ("tự hoàn thành giúp tôi đi").

## 2. Hardware checks added by Phase 16 (all NOT VERIFIED)
Add to the Phase 15 run list:

| # | Step | Pass if |
|---|---|---|
| 17 | Connect an older Wi-Fi Remote API camera (e.g. α6000-era) on a real phone | live view starts; no "CLEARTEXT not permitted" in the export |
| 18 | Unplug FX30 USB during live view, wait 3 s, press Disconnect | stays disconnected after 30 s |
| 19 | Over Wi-Fi, switch off the camera, wait for "Reconnecting", then connect another camera | SCAI stays on the new camera |
| 20 | Export diagnostics | serial shows as "••••xx" |
| 21 | Open Library, scroll 200+ items, press Home, open 3 heavy apps, return | no crash; thumbnails reload |
| 22 | 30-minute live view with all tools | no crash; heap growth < 20 MB; thread count stable |

## 3. Recommendations
1. Hardware session (Phase 15 runs 1–16 + the above).
2. Enable Dependabot on the repository for dependency CVEs.
3. Move the release signing key to the user's own storage (open since Phase 13).
