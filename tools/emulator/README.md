# Checking SCAI on an emulated phone

The unit tests run on the desktop Java and never meet Android itself. These steps put the signed release file on an emulator and
connect it to the simulated Sony camera, over Wi-Fi and over a **USB cable**. The camera is a simulation, so all this says something
about SCAI and Android, and nothing about a real FX30.

## 1. The phone

Any x86_64 emulator image from Android 10 on. It also works without hardware acceleration:

```
ANDROID_I_WANT_MY_TCG=yes emulator -avd <name> -no-window -no-audio -gpu swiftshader_indirect -accel off -no-snapshot -memory 3072 -cores 4
```

Things that look like faults of SCAI and are not:

* **A slow computer.** Without acceleration, Android is busy for ten minutes after it has started. Wait until the first number of
  `adb shell cat /proc/loadavg` is below 6. Before that, Android reports apps as "not responding". From Android 12 on, longer time limits
  help: `adb shell "su 0 setprop ro.hw_timeout_multiplier 4; su 0 setprop ctl.restart zygote"`, early while it starts.
* **A black screen.** The small `aosp_atd` images draw nothing until `adb shell su 0 setprop debug.hwui.drawing_enabled 1`, and SCAI has to
  be opened again after that. They have no notification shade and no questions about USB either; use a complete image (`default`) for those.
* **Android 10 leaves the emulator's Wi-Fi**, because it has no internet: `adb shell settings put global captive_portal_mode 0`, then join
  "AndroidWifi" again in the settings.

## 2. The camera

```
SCAI_SIM_MINUTES=60 ./gradlew testDebugUnitTest --tests '*SimulatorServer*'
```

It behaves like a new FX30 as far as that is known: it sends small 2M copies of the JPEG only, until SCAI changes that, and takes a photo
only after it has focused. `SCAI_SIM_CARD=<folder>` shows the files of a folder as its memory card instead. The other settings are
described in `SimulatorServer.kt`.

**Over Wi-Fi**, the emulated phone reaches it at the address `10.0.2.2` (Connect → Wi-Fi → by address).

## 3. The USB cable

The kernel of the images for Android 12, 13 and 17 has a virtual USB port (`vhci_hcd`); the images for 10 and for 14 to 16 that were
tried do not have it. Android sees what is plugged in there like a real device: it reads its description, asks the user, opens SCAI and
carries every transfer.

```
gcc -static -O2 -o tools/emulator/attach tools/emulator/attach.c          # once
java tools/emulator/UsbCamera.java 3240 15740 high                        # the camera's end of the cable; "super" for USB 3
tools/emulator/usb.sh prepare emulator-5554                               # once after the phone has started, with SCAI installed
tools/emulator/usb.sh in  emulator-5554 3240 high                         # plug in
tools/emulator/usb.sh out emulator-5554                                   # pull out
```

`prepare` starts Android's app layer once more, so wait for the phone to calm down again (step 1). With `ALWAYS=1` it also sets what a
tick at "always open SCAI" sets, which the small images need because they cannot ask.

`UsbCamera` makes a fault happen when a file with a certain name appears in its folder: `hang`, `stall`, `nozlp`. It prints the largest read
that Android asked for. While the live view runs, that must stay at 32768 bytes (see `UsbPtpTransport`).

For the memory card, start the camera with `SCAI_SIM_CARD=<folder>` and the cable with `java -Dmtp=1 …`.

## 4. A phone that cannot keep up

`tools/emulator/holdup.sh <serial>` stops the display driver for 2.5 seconds while the live view runs. On Android 10 the window then
loses its surface. SCAI has to ask for a new one and go on: the second number must not be 0 (0 with 0.7.1 and earlier).

## 5. What to check

`docs/design/TEST_REPORT.md` lists the conditions and the last results; `docs/RELEASE.md` says which of them a release needs. Read
`adb logcat` after every step: any `FATAL EXCEPTION` or `ANR in app.scai` counts, whatever the screen shows.
