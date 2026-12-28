#!/usr/bin/env python3
"""Looks through the finished app for classes that the oldest supported phone does not have.

    python3 tools/release/newer-classes.py scai.apk mapping.txt [oldest API, default 29]

An instruction such as check-cast needs its class even for a null value. On a phone without that class the app fails there with
NoClassDefFoundError. R8 adds such instructions when it merges classes, so neither lint nor a debug build shows them: in 0.8.0, before
it was handed over, Android 10 and 11 could not save a framed video for this reason (android.media.metrics.LogSessionId, from Media3).

Not every line is a fault: a method that is only called behind a check of the Android version is safe. Read each one. Needs
ANDROID_HOME with platform 36 (the list of what came with which Android) and the build tools (dexdump).
"""
import glob
import os
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile

if len(sys.argv) < 3:
    sys.exit(__doc__)
apk, mapping, oldest = sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 29
sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or sys.exit("ANDROID_HOME is not set")
versions = sorted(glob.glob(f"{sdk}/platforms/android-*/data/api-versions.xml"))
tools = sorted(glob.glob(f"{sdk}/build-tools/*/dexdump"))
if not versions or not tools:
    sys.exit("No platform or no build tools in ANDROID_HOME")

since = {f"L{c.get('name')};": float(c.get("since") or 1) for c in ET.parse(versions[-1]).getroot().iter("class")}
names = {}
for line in open(mapping, encoding="utf-8"):
    if line[0] not in " #" and " -> " in line:
        real, short = line.rstrip().rstrip(":").split(" -> ")
        names["L" + short.replace(".", "/") + ";"] = real

needs = re.compile(r"\|[0-9a-f]{4}: (check-cast|instance-of|const-class|new-instance)\S* .*?(\[*L[^;]+;) // type")
found = {}
with tempfile.TemporaryDirectory() as folder, zipfile.ZipFile(apk) as z:
    for dex in sorted(n for n in z.namelist() if re.fullmatch(r"classes\d*\.dex", n)):
        z.extract(dex, folder)
        dump = subprocess.Popen([tools[-1], "-d", f"{folder}/{dex}"], stdout=subprocess.PIPE, text=True, errors="replace")
        cls = method = ""
        for line in dump.stdout:
            if "Class descriptor" in line:
                cls = line.split("'")[1]
            elif line.startswith("      name          : '"):
                method = line.split("'")[1]
            elif m := needs.search(line):
                wanted = m.group(2).lstrip("[")
                if since.get(wanted, 0) > oldest:
                    found.setdefault((since[wanted], wanted[1:-1]), {}).setdefault((names.get(cls, cls), method), set()).add(m.group(1))
        if dump.wait():
            sys.exit(f"dexdump could not read {dex}")

for (api, wanted), places in sorted(found.items()):
    print(f"{wanted}  (Android API {api:g})")
    for (cls, method), kinds in sorted(places.items()):
        print(f"    {cls}.{method}: {', '.join(sorted(kinds))}")
print(f"{len(found)} newer classes in {sum(len(p) for p in found.values())} methods, counted from API {oldest}")
