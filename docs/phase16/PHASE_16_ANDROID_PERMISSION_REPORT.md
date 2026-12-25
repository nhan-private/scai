# Phase 16 — Android permission report

> **Changed in 0.7.0-beta (2026-12-25).** A Wi-Fi search no longer asks for the location permission: none of the
> Android calls SCAI makes for it needs that permission ([Google's list](https://developer.android.com/develop/connectivity/wifi/wifi-permissions)).
> Location is now requested only on Android 10–11 and only for Bluetooth, with an explanation shown first.

All permissions in `app/src/main/AndroidManifest.xml`, why each is needed, when it is requested, and what
happens if it is denied. No permission was added in Phase 16. Evidence: CODE. Behaviour on a real phone:
**NOT VERIFIED**.

| Permission | API range | Why | Requested | If denied |
|---|---|---|---|---|
| INTERNET | all | PTP/IP sockets and Remote API HTTP to the camera (LAN only, see P16-D1) | install-time | n/a |
| ACCESS_NETWORK_STATE, CHANGE_NETWORK_STATE | all | bind sockets to the camera Wi-Fi network | install-time | n/a |
| ACCESS_WIFI_STATE, CHANGE_WIFI_STATE | all | join the camera access point (WifiNetworkSpecifier) | install-time | n/a |
| CHANGE_WIFI_MULTICAST_STATE | all | SSDP discovery of Remote API cameras | install-time | n/a |
| NEARBY_WIFI_DEVICES (`neverForLocation`) | 33+ | Wi-Fi join / discovery | before Wi-Fi scan/join (`ConnectionPolicy` lists the set per API level) | Wi-Fi scan/join cannot run; USB unaffected |
| ACCESS_FINE/COARSE_LOCATION | ≤ 32 only | Wi-Fi/BLE scanning on old Android | before Wi-Fi/BLE scan | same as above |
| BLUETOOTH, BLUETOOTH_ADMIN | ≤ 30 only | BLE remote on old Android | install-time | n/a |
| BLUETOOTH_SCAN (`neverForLocation`), BLUETOOTH_CONNECT | 31+ | BLE remote (shutter/record/AF), Wi-Fi handoff | at BLE scan/Connect (ConnectScreen asks again on tap) | BLE pairing does not start; USB/Wi-Fi unaffected |
| CAMERA | all | UVC / USB Streaming / HDMI capture shows as an external camera | at external-video source | external source unavailable; PTP live view unaffected |
| RECORD_AUDIO | all | audio meters from USB Streaming | only when user enables meters | meters stay off |
| READ_MEDIA_IMAGES/VIDEO/VISUAL_USER_SELECTED | 33+ | Library: browse phone media not created by SCAI | Library screen | SCAI's own files still listed |
| READ_EXTERNAL_STORAGE | ≤ 32 | same, older Android | Library screen | same |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_CONNECTED_DEVICE | all/34+ | keep the camera session alive in background | with connection | n/a |
| POST_NOTIFICATIONS | 33+ | the foreground-service notification | first launch | service still runs; notification hidden |
| WAKE_LOCK | all | keep the link alive during long transfers | install-time | n/a |
| USB device permission (UsbManager) | all | open the camera USB interface | on USB connect | connection reports "USB permission denied" |

**Minimum-permission review:** every permission maps to a feature. Location is capped at API 32 and
the modern scan permissions are `neverForLocation`. No storage-wide permission (`MANAGE_EXTERNAL_STORAGE`)
and no `WRITE_EXTERNAL_STORAGE` are requested; writing goes through MediaStore or a folder picked with SAF.

**Permission revocation while running:** Android kills the process when a runtime permission is revoked
from Settings; on restart SCAI re-checks before use. USB permission revocation happens by unplugging,
which is handled as a link drop (see connection recovery report). Not tested on hardware.
