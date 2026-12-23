#!/usr/bin/env bash
# Builds a local Jump add-on repository from the reference extensions and MCP add-on APK.
#
# Usage: scripts/package-addon-repo.sh [output-dir]
# Optional: ADDON_BASE_URL=https://github.com/user/repo/releases/download/v1.0.0/
#           prefixes version download URLs (default: relative filenames).
set -euo pipefail

cd "$(dirname "$0")/.."
OUT="${1:-build/addon-repo}"
mkdir -p "$OUT"
OUT_ABS="$(cd "$OUT" && pwd)"

export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/android/sdk}"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.local/android/gradle-home}"

echo "Building add-on APKs..."
./gradlew --no-daemon -q :addons:mcp-server:assembleDebug :addons:scripts:assembleDebug

cp "addons/mcp-server/build/outputs/apk/debug/mcp-server-debug.apk" "$OUT_ABS/mcp-server-1.0.0.apk"
cp "addons/scripts/build/outputs/apk/debug/scripts-debug.apk" "$OUT_ABS/scripts-1.0.3.apk"

python3 - "$OUT_ABS" <<'PY'
import hashlib
import json
import os
import sys
import zipfile
from pathlib import Path

out = Path(sys.argv[1])
root = Path.cwd()
base = os.environ.get("ADDON_BASE_URL", "")


def meta(path):
    data = path.read_bytes()
    return hashlib.sha256(data).hexdigest(), len(data)


addons = []
for ext_name in ["sample-extension"]:
    ext_dir = root / "addons" / ext_name
    manifest = json.loads((ext_dir / "addon.json").read_text())
    version = manifest["version"]
    zip_name = f"{ext_name}-{version}.zip"
    zip_path = out / zip_name
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as z:
        for p in sorted(ext_dir.rglob("*")):
            if p.is_file():
                z.write(p, p.relative_to(ext_dir).as_posix())
    sha, size = meta(zip_path)
    addons.append({
        "id": manifest["id"],
        "name": manifest["name"],
        "type": "extension",
        "description": manifest.get("description", ""),
        "icon": manifest.get("icon", ""),
        "source": f"https://github.com/mhs003/jump/tree/master/addons/{ext_name}",
        "permissions": manifest.get("permissions", []),
        "versions": [
            {
                "version": version,
                "versionCode": manifest.get("versionCode", 1),
                "apiVersion": manifest.get("apiVersion", 1),
                "minJumpVersion": manifest.get("minJumpVersion", "0.11.0"),
                "url": base + zip_name,
                "sha256": sha,
                "size": size,
                "permissions": manifest.get("permissions", []),
                "changelog": "Initial release",
            }
        ],
    })
    print(f"  {zip_name}: {size} bytes, sha256 {sha}")

scripts_apk = out / "scripts-1.0.3.apk"
scripts_sha, scripts_size = meta(scripts_apk)
addons.append({
    "id": "dev.alge.jump.addon.scripts",
    "name": "Userscripts",
    "type": "service",
    "description": "Run user scripts on matching pages.",
    "icon": "source",
    "source": "https://github.com/mhs003/jump/tree/master/addons/scripts",
    "permissions": ["page.scripts"],
    "versions": [
        {
            "version": "1.0.3",
            "versionCode": 4,
            "apiVersion": 2,
            "minJumpVersion": "0.12.0",
            "url": base + "scripts-1.0.3.apk",
            "sha256": scripts_sha,
            "size": scripts_size,
            "permissions": ["page.scripts"],
            "changelog": "Added add-on icon metadata.",
        }
    ],
})

apk = out / "mcp-server-1.0.0.apk"
apk_sha, apk_size = meta(apk)
addons.append({
    "id": "dev.alge.jump.addon.mcp",
    "name": "MCP Server",
    "type": "service",
    "description": "Localhost MCP server that lets an AI agent control Jump Browser.",
    "source": "https://github.com/mhs003/jump/tree/master/addons/mcp-server",
    "permissions": ["browser.control"],
    "versions": [
        {
            "version": "1.0.0",
            "versionCode": 1,
            "apiVersion": 1,
            "minJumpVersion": "0.11.0",
            "url": base + "mcp-server-1.0.0.apk",
            "sha256": apk_sha,
            "size": apk_size,
            "permissions": ["browser.control"],
            "changelog": "Initial release",
        }
    ],
})

repo = {
    "schema": 1,
    "name": "Jump Add-ons",
    "homepage": "https://github.com/mhs003/jump",
    "addons": addons,
}
(out / "repo.json").write_text(json.dumps(repo, indent=2) + "\n")
print(f"Wrote {out / 'repo.json'}")
print(f"  scripts-1.0.3.apk: {scripts_size} bytes, sha256 {scripts_sha}")
print(f"  mcp-server-1.0.0.apk: {apk_size} bytes, sha256 {apk_sha}")
PY
