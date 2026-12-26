#!/bin/bash
# Holds up the display driver of an emulated phone, so that Android cannot put the screen together for a moment. See README.md.
#   holdup.sh <serial> [milliseconds]
# SCAI must be on the screen with something that moves, best the live view. Android 10 then gives up SCAI's window
# ("reserveNext failed"). SCAI has to notice it ("SCAI/Window") and go on drawing.
# ADB=<path of adb>
set -u
adb="${ADB:-adb} -s ${1:?which phone? see: adb devices}"
ms=${2:-2500}
frames() {
    $adb shell dumpsys gfxinfo app.scai reset > /dev/null; sleep 6
    $adb shell dumpsys gfxinfo app.scai | grep -m1 'Total frames rendered' | grep -oE '[0-9]+'
}
echo "drawn in 6 s before: $(frames)"
start=$($adb shell "date '+%m-%d %H:%M:%S.000'" | tr -d '\r')
# Not the composer itself (surfaceflinger): SCAI would then wait for its answer and not for a free buffer.
$adb shell "su 0 sh -c 'p=\$(ps -A -o PID,NAME | grep graphics.composer | head -1 | sed s/android.*//); kill -STOP \$p; usleep ${ms}000; kill -CONT \$p'"
sleep 4
$adb logcat -d -T "$start" | grep -E 'dequeueBuffer failed|reserveNext failed|Surface lost|SCAI/Window|FATAL EXCEPTION'
echo "drawn in 6 s after:  $(frames)"
