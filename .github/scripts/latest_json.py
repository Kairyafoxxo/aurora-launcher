"""Writes latest.json, the manifest installed launchers read to find and verify updates.

Usage: latest_json.py <release dir> <version> <download base URL>
Skips quietly when nothing was signed (no TAURI_SIGNING_PRIVATE_KEY secret).
"""
import datetime
import json
import os
import sys

folder, version, base = sys.argv[1:4]
files = os.listdir(folder)


def entry(suffix, exclude=()):
    for name in sorted(files):
        if name.endswith(suffix) and not any(x in name for x in exclude) and name + ".sig" in files:
            with open(os.path.join(folder, name + ".sig")) as f:
                return {"signature": f.read().strip(), "url": f"{base}/{name}"}
    return None


platforms = {}
nsis = entry("-setup.exe")
msi = entry(".msi")
mac = entry(".app.tar.gz")
appimage = entry(".AppImage")
deb = entry(".deb")
rpm = entry(".rpm")
if nsis:
    platforms["windows-x86_64"] = nsis
    platforms["windows-x86_64-nsis"] = nsis
if msi:
    platforms["windows-x86_64-msi"] = msi
    platforms.setdefault("windows-x86_64", msi)
if mac:  # universal build serves both
    platforms["darwin-aarch64"] = mac
    platforms["darwin-x86_64"] = mac
if appimage:
    platforms["linux-x86_64"] = appimage
    platforms["linux-x86_64-appimage"] = appimage
if deb:
    platforms["linux-x86_64-deb"] = deb
if rpm:
    platforms["linux-x86_64-rpm"] = rpm

if not platforms:
    print("No signed installers found; not writing latest.json.")
    sys.exit(0)

manifest = {
    "version": version,
    "notes": f"Aurora Launcher {version}. See the release page for what changed.",
    "pub_date": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    "platforms": platforms,
}
with open(os.path.join(folder, "latest.json"), "w") as f:
    json.dump(manifest, f, indent=2)
print(json.dumps(manifest, indent=2))
