#!/bin/bash
# The USB port of an emulated phone. The other end of the cable is UsbCamera.java on this computer. See README.md.
#   usb.sh prepare <serial>                    once after booting, with SCAI installed: lets Android accept devices on a cable
#   usb.sh in      <serial> [port] [high|super]
#   usb.sh out     <serial>
#   usb.sh state   <serial>
# ADB=<path of adb>   ATTACH=<path of the built attach>   ALWAYS=1 with prepare: as if "always open SCAI" had been ticked already
set -u
here=$(cd "$(dirname "$0")" && pwd)
serial=${2:?which phone? see: adb devices}
adb="${ADB:-adb} -s $serial"
hub=/sys/devices/platform/vhci_hcd.0

case ${1:-} in
prepare)
    # Emulator images leave out the feature "USB host". It is declared in a copy of the vendor's list, laid over the original in
    # memory (gone after a reboot), and Android's app layer is started once more to read it.
    script=$(mktemp)
    cat > "$script" <<'PHONE'
while mount | grep -q ' /vendor/etc/permissions '; do umount /vendor/etc/permissions || break; done
set -e
copy=/data/local/tmp/permissions
rm -rf $copy; mkdir -p $copy; cp -a /vendor/etc/permissions/. $copy/
echo '<?xml version="1.0" encoding="utf-8"?><permissions><feature name="android.hardware.usb.host" /></permissions>' > $copy/android.hardware.usb.host.xml
for f in $copy/*; do [ -e "$f" ] || rm -f "$f"; done
chown -R root:root $copy; chmod 755 $copy; chmod 644 $copy/*.xml; chcon -R u:object_r:vendor_configs_file:s0 $copy
mount -o bind $copy /vendor/etc/permissions
if [ -n "$ALWAYS" ]; then
    list=/data/system/users/0/usb_device_manager.xml
    echo '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><settings><preference package="app.scai" user="0"><usb-device vendor-id="1356" product-id="4095" class="0" subclass="0" protocol="0" manufacturer-name="Sony" product-name="ILME-FX30" serial-number="SIM00000000001" /></preference></settings>' > $list
    chown system:system $list; chmod 600 $list; restorecon $list
fi
ls $copy | grep usb.host
PHONE
    $adb push "$script" /data/local/tmp/usb-prepare.sh > /dev/null; rm -f "$script"
    $adb shell "su 0 env ALWAYS=${ALWAYS:-} nsenter -t 1 -m sh /data/local/tmp/usb-prepare.sh"
    # The kernel's virtual cable has no rule in the phone's security policy.
    $adb shell "su 0 setenforce 0; su 0 stop; sleep 3; su 0 setprop sys.boot_completed 0; su 0 start"
    until [ "$($adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do sleep 5; done
    until $adb shell service check package 2>/dev/null | grep -q ': found'; do sleep 5; done
    $adb shell pm list features | grep usb
    ;;
in)
    port=${3:-3240}
    [ "${4:-high}" = super ] && at="8 5" || at="0 3"
    $adb push "${ATTACH:-$here/attach}" /data/local/tmp/attach > /dev/null && $adb shell chmod 755 /data/local/tmp/attach
    $adb reverse tcp:3240 "tcp:$port" > /dev/null
    $adb shell "su 0 /data/local/tmp/attach 3240 $at"
    ;;
out)
    $adb shell "su 0 sh -c 'echo 0 > $hub/detach; echo 8 > $hub/detach'" 2>/dev/null
    ;;
state)
    $adb shell "su 0 cat $hub/status" | grep -v ' 004 000 '
    ;;
*)
    sed -n '2,8p' "$0"; exit 2
    ;;
esac
