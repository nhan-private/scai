# Phase 16 — Autonomous decision log

Authorized by the Phase 16 brief §9 and the user's "tự hoàn thành giúp tôi đi". Verification labels:
TEST = automated; CODE = review only; HW = NOT VERIFIED for every item.

| # | Question / uncertainty | Decision | Reasoning / evidence | Implemented | Verification | Remaining risk |
|---|---|---|---|---|---|---|
| D1 | Phase gate: Phase 15 not explicitly approved | Treat the Phase 16 brief + "tự hoàn thành" as approval, as in Phases 07–15 | user instruction | n/a | n/a | none |
| D2 | Remote API needs HTTP but Android blocks cleartext (P16-D1). Allow it? | Allow cleartext in NSC **and** refuse every non-local IP literal in code | NSC cannot scope by IP; the cameras have no HTTPS (Sony Camera Remote API docs); code guard keeps the exposure to the LAN | yes | TEST `LocalAddressTest` | LAN eavesdropping possible (protocol limit) |
| D3 | Accept host names for Remote API? | No; IP literals only, no DNS lookup | prevents DNS-rebinding to public hosts; cameras advertise IPs via SSDP | yes | TEST | a user typing a host name gets an error |
| D4 | How to stop reconnect overriding a user action (P16-D2) | Monotonic connect epoch checked inside the connect mutex and after every backoff | smallest change; no new states; proven by a failing-then-passing test | yes | TEST `ConnectionRecoveryTest` | none known |
| D5 | Serial in diagnostics: remove or mask? | Mask to last 2 characters | support still distinguishes two bodies; full serial identifies an owner | yes | TEST | none |
| D6 | Reply size limits | 2 MB JSON, 512 KB SSDP description | largest real replies are a few KB (getAvailableApiList, event lists) | yes | TEST | a firmware with a huge reply would fail with "reply too large" — visible, not silent |
| D7 | FileProvider roots | Keep `files/`, drop `cache` and `external-files` | stored share URIs from older versions point into `files/` | yes | TEST (paths file check) | none |
| D8 | Memory pressure policy | Clear thumbnail caches at UI_HIDDEN+ only | they rebuild on demand; live-view buffers are needed and bounded | yes | TEST `MemoryTrimTest` | none |
| D9 | USB PendingIntent MUTABLE | Keep | UsbManager must add the device extra; explicit package prevents redirection | no change | CODE | none |
| D10 | Dependency vulnerability scan | Document versions; recommend Dependabot/OWASP | no vulnerability database reachable offline | docs | n/a | an unknown CVE could exist |
| D11 | Release logcat at INFO level | Keep | logs hold no secrets after D5; useful for support | no change | CODE | other apps cannot read logcat on modern Android |
| D12 | Pre-existing flaky UI test P15-K8 | Keep it ignored with documented reason | environment-caused (fails identically on Phase 14 commit) | carried | TEST evidence from Phase 15 | LUT dialog UI not covered by automation |
| D13 | Version | 0.6.3-beta (versionCode 11), same signing key | behaviour change (Remote API now works on phones) | yes | build | none |
