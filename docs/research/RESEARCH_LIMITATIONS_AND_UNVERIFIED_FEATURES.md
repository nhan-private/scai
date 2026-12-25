# Research limitations and unverified features

Research date: 2026-12-01. This report lists what could **not** be confirmed, so nothing here is
mistaken for a finding.

## 1. Access limitations (what could not be read)

| Source | Failure | Consequence |
|---|---|---|
| developer.sony.com (including the legacy Camera Remote API) | fetch tool refuses the host | The legacy API's model list, feature list and end-of-support statement were seen **only as search-engine snippets**: unverified |
| www.sony.com support articles | fetch tool refuses the host | E-mount licensing statements not found |
| www.sony.net (Creators' App supported cameras and Android versions; FX30 support page; Monitor & Control support page) | DNS failure (outside the allowed network) | **Creators' App model list and minimum Android version: unknown** |
| imagingedge.sony.net, alphauniverse.com, gethypoxic.com | DNS failure | Imaging Edge Mobile details, E-mount licensing posts and a BLE write-up unread |
| pro.sony and sony.eu press pages | HTTP 403 | Press statements unread (search snippets only) |
| Camera Remote SDK API reference, README, sample code; Camera Remote Command Reference | Not linked/gated by application | **Per-model interface and function support, exact PTP opcodes and the authenticated-Wi-Fi handshake: unknown** |
| developer.android.com external-camera page | HTTP 404 | UVC/`LENS_FACING_EXTERNAL` behaviour on Android not verified from official text |
| libgphoto2 `config.c` | HTTP 429 | Sony property/handshake handling for newer cameras not read |
| Creators' App PDF | binary, unreadable | HTML pages used instead |

**If you want these read:** the DNS failures mean the hosts need to be allowed for the research
session (www.sony.net, imagingedge.sony.net, alphauniverse.com, gethypoxic.com); the
developer.sony.com and www.sony.com refusals come from the fetch tool itself. Alternatively paste or
upload the documents.

## 2. Partial reads and model summaries

* Licence agreements (SDK, Command): about the first 39,900 characters were verbatim; the remainder
  was a **model-written summary**. Clauses at the end (liability, termination, registration and
  commercial-use details) are unverified.
* libgphoto2 `ptp.h`: only the first 39,913 of 240,900 characters were verbatim. The tool's summary of
  the unread middle **contradicted** the verbatim part (it denied that a Sony vendor id existed), so
  **nothing from the unread part is used**. The live-view object handle `0xFFFFC002`, the in-memory
  object `0xD215` and "PC Remote" strings were not seen in the verbatim part.
* Imaging Edge "Supported Devices": the ✓ marks could not be mapped to columns, so per-model
  function support from that page is **not used**.
* The Monitor & Control and Creators' App statements are from the HTML Help Guides; they describe
  those apps, not the protocol third parties can use.

## 3. Conflicting or ambiguous evidence

| Item | Conflict | Treatment |
|---|---|---|
| FX30 USB Streaming 4K frame rate | The FX30 Help Guide page read directly says **4K 14.99p/12.5p**; a search snippet from another Sony guide mentioned 4K 30p/25p | The directly read FX30 page is used |
| "Access Authen. Off" wording | "without authentication or encryption via SSH connection" can be read two ways | Quoted verbatim; no conclusion drawn about SSH being on or off |
| BLE command codes | Forks of the community BLE project map the shutter/focus codes differently | All BLE codes treated as unverified |
| "PTP 2" vs "PTP 3" | Sony's wording (S2) and the community's (C3) are not mapped to opcodes | Flagged as open question G1/G8 |

## 4. Not investigated (out of reach or out of scope)

* Sony's E-mount licensing statements and third-party manufacturer documentation (lens report is
  therefore minimal).
* The FX30's real USB descriptors, endpoints and speed; its live-view frame size and rate; its
  PTP device info and property table. **These require the camera.**
* Camera firmware release notes (the FX30 Version page was not read, so the current firmware is
  unknown).
* Imaging Edge Mobile, Sony's smartphone apps for older cameras, and Sony Catalyst/Content Browser.
* Behaviour on specific phones (UVC support, USB speed, Wi-Fi binding).
* Legal questions on third-party use of the protocol and the SDK licence for a personal,
  non-commercial project.

## 5. Unverified statements in SCAI's own earlier documents

These were written in earlier steps and are **not supported by evidence found in this research**:

| Statement (where) | Status |
|---|---|
| Remote live view is "~VGA–XGA JPEG" (CONNECTIVITY.md, COMPATIBILITY.md, KNOWN_LIMITATIONS.md, MONITORING.md) | **No source**; the actual FX30 size is unknown |
| Per-model "connections SCAI can use" in `CameraDatabase` and COMPATIBILITY.md (generation labels, e.g. FX6 "USB MTP, HDMI", ZV-E10 "Wi-Fi Remote API") | SCAI's inference; several entries are not backed by Sony's lists |
| "Wi-Fi Access Authen. is on by default" (CONNECTIVITY.md) | Not confirmed by the pages read in that session. **Confirmed on 2026-12-25:** the FX30 "List of default setting values" (TP1000888857) says On |
| "The resolution is also in Diagnostics" (UI_DESIGN.md, STEP 8) | **Incorrect**; corrected in place |
| "The trace contains the data needed to see per-frame timings" (my own reading before checking the code) | **Incorrect**: live-view transactions are summarised (G17) |
| BLE command codes, scan filter byte | Unverified (G9) |

## 6. What this research cannot establish

* That SCAI **works** or **does not work** with the FX30. No log from the FX30 was available.
* That any camera-specific cell in the compatibility matrix will behave as listed.
* That a third-party lens behaves like a Sony lens through the camera.

## 7. A note on tool output

One of the fetch results (reported by a research subagent) contained unrelated text about creating
a document in a "Claude Docs" tool. It was not part of this task and was ignored.
