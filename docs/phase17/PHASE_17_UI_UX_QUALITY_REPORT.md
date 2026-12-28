# Phase 17 — UI/UX quality report

No redesign. The dark Liquid Glass design, navigation and animations are unchanged. Evidence: source review, Robolectric
screenshot tests (`UiScreenshotTest`, Phase 11–13 English/Vietnamese captures), and the new translation test.
**Touch feel and readability on a real phone screen: NOT VERIFIED.**

| Area | Finding | Action |
|---|---|---|
| Vietnamese coverage | 12 of 437 literal UI strings had no translation: USB/Wi-Fi/Bluetooth setup help, Access Authen. explanation, "Live view" tab label, live-view stopped/resume notices, "movie recording not available", "no photography settings" | Translated (natural wording, camera menu names kept in English because the camera shows them in English); `TranslationCoverageTest` now fails the build on any new untranslated literal |
| Terminology | Vietnamese text mixed "Live view" and "Live View" (7 entries) | Unified to "Live View" |
| Connection status | states Connecting / Connected / Reconnecting (attempt n) / Failed with a reason are shown; USB unplug explains what to do | OK |
| Unsupported controls | hidden or marked by capability (Phase 07/11) | OK |
| Loading / empty / error states | present in Library, Transfers, Monitor (Phase 12/13 screenshots) | OK |
| Control feedback | sending / applied / not applied per control (Phase 07) | OK |
| Performance-costly decoration | none added | — |

Remaining: strings built at runtime (camera-reported names, raw "Code 0x…" values) are not translatable by design.
