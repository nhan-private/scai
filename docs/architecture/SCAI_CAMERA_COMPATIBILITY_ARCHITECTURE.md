# SCAI camera compatibility architecture (M01, M02, M03)

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). Evidence:
- [SONY_CAMERA_COMPATIBILITY_MATRIX](../research/SONY_CAMERA_COMPATIBILITY_MATRIX.md), [liveview/SONY_MULTI_CAMERA_PROTOCOL_MATRIX](../liveview/SONY_MULTI_CAMERA_PROTOCOL_MATRIX.md)
- [package 02](../research/MASTER_RESEARCH_PACKAGE/02_SONY_COMPATIBILITY_AND_PROTOCOLS.md), [package 05](../research/MASTER_RESEARCH_PACKAGE/05_FEATURE_AND_LENS_COMPATIBILITY.md)
- Code: `CameraDatabase.kt`, `SonyCapabilityDetector.kt`

## 1. Principle

SCAI never assumes two Sony bodies behave alike. Each feature is enabled from three inputs, in this order of authority [REC]:
1. **Runtime detection.** What the connected body reports now: operations, SDIO vendor codes, property table, Remote API list, Camera2 characteristics.
2. **Verified overrides.** Behaviour confirmed on that model and firmware by a hardware export (e.g. "0x9205 stalls this body"; "live-view retry wait 15 ms").
3. **Static registry.** Sony-documented expectations per model and connection, plus the verification state.

The registry can **restrict** (deny an operation known to be harmful, explain a missing feature). It can never **grant** a feature the body did not report. This is today's rule for controls [CODE `SonyCapabilityDetector`]; the design extends it to live view, transfer and lenses.

## 2. Current state (inspected)

| Piece | What it does | Gap |
|---|---|---|
| `SonyCapabilityDetector.detect` | Decides `PROPERTY_CONTROL`, `STILL_CAPTURE`, `HALF_PRESS`, `DIRECT_TRANSFER_ORIGINAL`, `CONTINUOUS_SHOOTING`, `LIVE_VIEW`, `MOVIE_RECORD`, `TOUCH_AF`, `MANUAL_FOCUS_DRIVE`, `BATTERY_INFO` from operations and codes, each with an evidence string | Good: keep. `LIVE_VIEW` is inferred (GetObject + SDIO); it is confirmed only by the first frame |
| `RemoteApiCamera` | Capabilities from `getAvailableApiList` | Good |
| `CameraDatabase` | ~82 hand-written models: family, year, `Generation` (LEGACY / REMOTE_API / PC_REMOTE / CREATORS), declared `Conn` set; `features()` derives FULL / PARTIAL / CAMERA / PLATFORM rows | **No "not yet verified" state.** Rows derived from *declared* connections (G10). In-app text still says "~VGA–XGA" (F7). "Live view FULL" shown for any declared connection (G11) |
| Model-specific behaviour | None (same loop, delays and polls for every body) | Required ([multi-model §4](../research/LIVE_VIEW_MULTI_MODEL_INVESTIGATION.md)) |

## 3. Support states (four, used everywhere)

| State | Definition | Who may set it |
|---|---|---|
| **Fully supported** | Works on this model × connection × firmware, **confirmed by a hardware test** recorded in `docs/evidence/` | Only from a passing H-test export |
| **Partially supported** | Works with documented limits (e.g. Remote API postview only), confirmed on hardware, or documented by Sony with limits | Hardware test or [OFFICIAL] page with limits |
| **Unsupported** | Sony documents it as unavailable (e.g. control during USB Streaming, V11/V19), or the protocol/Android cannot do it (e.g. movie transfer over PC Remote) | [OFFICIAL] or [CODE]-proven platform limit |
| **Not yet verified** | Expected from Sony's lists or protocol knowledge, never tested | **Default for everything today** |

Today every camera-facing row for every model is **Not yet verified**. The FX30 rows backed by its Help Guide are "Not yet verified (documented by Sony)". The UI shows the state and its source; it never shows a ✔ for "Not yet verified" (fixes G11).

## 4. Data model

```kotlin
// Design sketch (Phase 05), not code in the repository.
enum class Verification { FULL, PARTIAL, UNSUPPORTED, NOT_VERIFIED }
enum class ProtocolFamily { SONY_PTP_SDIO, SONY_REMOTE_API, PTP_MTP, UVC, SONY_BLE_REMOTE }

data class FeatureStatus(val feature: Feature, val state: Verification, val source: String /* S3a, H4 export id, … */, val note: String = "")

data class RegistryEntry(                 // static, versioned JSON asset (replaces the Kotlin table)
    val modelCodes: List<String>,         // "ILME-FX30", USB product ids when known
    val family: Family, val generation: Generation,
    val connections: Map<Conn, List<FeatureStatus>>,
    val firmwareNotes: List<String>,      // "USB Streaming needs 2.00" etc.
    val sources: List<String>,
)

data class VerifiedOverride(              // only from hardware exports
    val model: String, val firmwareRange: String, val connection: Conn,
    val denyOperations: Set<Int> = emptySet(),        // e.g. 0x9205 on a body proven to stall (K2)
    val liveView: LiveViewProfileOverride? = null,    // scheduler params, request-sequence probe, quality
    val movieStateMap: Map<Long, Boolean>? = null,    // 0xD21D values confirmed
    val evidence: String,                             // export file name
)

data class CameraProfile(                 // per session, observable
    val identity: CameraIdentity, val connection: ConnectionKind, val family: ProtocolFamily,
    val sdioProtocolLevel: Int?,          // camera-reported (e.g. 200/300)
    val capabilities: Set<Capability>, val evidence: Map<Capability, String>,
    val registry: RegistryEntry?, val overrides: List<VerifiedOverride>,
    val liveView: LiveViewProfile,        // learned (Tcam, frame size, reply classes) + overrides
    val link: LinkInfo,                   // USB 2/3, Wi-Fi
    val lens: LensInfo?,                  // M15, only if reported
)
```

The registry moves from Kotlin code to a **versioned JSON asset** (`assets/compat/registry-vN.json`) with a schema test, so adding or correcting a model is a data change reviewed against its source [REC]. `CameraDatabase`'s current content is migrated 1:1, with every state set to `NOT_VERIFIED` and the "~VGA–XGA" text removed.

## 5. Capability detection flow

```mermaid
flowchart TD
  A[Link up: USB device / Wi-Fi host / BLE] --> B{Transport}
  B -->|USB| C[Read USB descriptors]
  C --> C1{Video interface?}
  C1 -->|yes| UV["USB Streaming → UvcSource<br/>Control: Unsupported (V11)"]
  C1 -->|no| D[PTP GetDeviceInfo]
  B -->|Wi-Fi| W{SSDP / probe}
  W -->|Remote API description| RA[Remote API adapter<br/>getAvailableApiList]
  W -->|PTP/IP 15740| D
  D --> E{SonySdioConnect 0x9201 supported?}
  E -->|no| MTP["PTP/MTP card adapter<br/>browse/import only"]
  E -->|yes| F["SDIO handshake<br/>record camera protocol level"]
  F --> G["0x9209 property table<br/>+ vendor codes (0x9202)"]
  G --> H[SonyCapabilityDetector → capabilities + evidence]
  RA --> H2[Remote API capabilities]
  H & H2 & MTP --> I[Registry lookup by model code]
  I --> J[Apply verified overrides model×firmware×connection]
  J --> K[Precondition check M16:<br/>phone paired? playback? card? link speed]
  K --> L[CameraProfile published]
  L --> M[UI shows only reported features;<br/>states + sources in Info/Compatibility]
  L --> N[Live view first frames → LiveViewProfile learned]
  N --> L
```

## 6. Adding a new camera model

1. **Without any code change**, a new body works at the level runtime detection allows, shown as "Not yet verified".
2. To improve support:
   1. Collect a diagnostics export (H1–H6 subset) on the body.
   2. Add or adjust its registry entry (JSON) with sources.
   3. Add a `VerifiedOverride` only for behaviour seen in the export.
   4. Commit the export as a test fixture (DeviceInfo, vendor info, property table bytes).
   5. Fixture tests replay the detection so a later change cannot silently alter that body's capabilities.
3. A new **adapter** is only justified by a new protocol family (e.g. an officially documented PTP-3 command set: D2). Per-model subclasses are not allowed [REC]. This isolates new models from existing ones.

## 7. Generation handling

| Generation (registry) | Protocol family | Live-view source | Control | Transfer | Distinctive handling |
|---|---|---|---|---|---|
| Legacy | PTP/MTP | none | none | MTP import | Browse/import only |
| Remote API era 2013–2016 | Remote API (Wi-Fi); some USB PC Remote | Remote API push; PTP pull where present | JSON-RPC; relative settings on some USB bodies | Postview (Original if offered) | Size adaptation (§11 of the LV design); no RAW over Remote API [CODE] |
| PC Remote era 2016–2020 | SONY_PTP_SDIO (level ~200 [UNVERIFIED]) | PTP pull | 0x9205/0x9207 | Direct originals via 0xFFFFC001 | Operation deny-list if any body stalls (K2) |
| Creators' era 2020+ (FX30) | SONY_PTP_SDIO (level 300 "PTP 3" [UNVERIFIED C3]); PTP-IP with Access Authen.; UVC | PTP pull; UVC; HDMI→UVC | as above; **Wi-Fi only with Access Authen. Off + pairing** until D5 | as above; movies via MTP mode | SDIO level recorded; PTP 2 deprecation watch (K1, D2) |
| Cinema Line (FX30/FX3/FX3A/FX6/FX2) | as Creators' era where listed by Sony | as above | as above | as above | FX3/FX3A/FX2 most plausible next bodies (listed together in S1/S5) [INFERRED] |

**Firmware-dependent functionality:**
- `CameraIdentity.firmware` comes from DeviceInfo [CODE]. Registry `firmwareNotes` and override `firmwareRange` carry Sony's statements (e.g. Creators' App needs FX30 firmware ≥ 2.00 [OFFICIAL V12, partly]).
- A feature that needs newer firmware shows "Not available with firmware X; Sony lists Y" instead of disappearing silently.

## 8. Per-dimension variability and how it is handled

| Dimension | Varies by | Mechanism |
|---|---|---|
| Connection protocols | generation, model, camera menu | M01 identification + registry `connections` |
| Live-view capability (rate, size, quality options, reply codes) | model, firmware, scene, settings | Learned `LiveViewProfile` + overrides; scheduler adapts (LV design §7) |
| Photography controls | model, mode, lens | Property table at runtime (writable/enabled flags); controls hidden or explained |
| Video settings (format, recording setting, S&Q, picture profile, Cine EI) | model, mode | Property table; value labels from `SonyProps` tables; unknown codes shown raw under "All properties" [CODE] |
| Media transfer | connection mode | PC Remote: captured originals only; MTP: card browse incl. movies; Remote API: postview |
| Movie state values (0xD21D) | body | `MovieStateTracker` learning (exists) + override map when verified |
| Unsafe operations | body | `denyOperations` in overrides |

## 9. Current compatibility statement (honest, for the app's Info screen)

| Model group | State |
|---|---|
| ILME-FX30 | USB Remote Shooting / MTP / USB Streaming / Wi-Fi (Access Authen. Off): **Not yet verified (documented by Sony)**. Wi-Fi with Access Authen. On: **Unsupported in SCAI** (SSH not implemented) |
| FX3, FX3A, FX2, other Creators'-era bodies | Not yet verified (Sony toolkit lists) |
| PC Remote and Remote API era | Not yet verified (SCAI's own table; Sony lists partly unreachable) |
| All models: control during USB Streaming | Unsupported (OFFICIAL V11/V19) |
| All models: Bluetooth live view / settings / files | Unsupported (no documented protocol) |

## 10. Tests for this architecture

- Registry schema test: every entry has a state and a source; "Fully supported" requires an evidence file that exists.
- Fixture replay per verified body (DeviceInfo, vendor info, property table) → expected capabilities.
- Override safety test: an override can remove a capability or an operation but cannot add a capability the fixture did not report.
- UI test: "Not yet verified" never renders as ✔.
