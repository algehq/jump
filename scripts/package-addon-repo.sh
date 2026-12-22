#!/usr/bin/env bash
# Builds a local Jump add-on repository from the sample extension and MCP add-on APK.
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

echo "Building MCP add-on APK..."
./gradlew --no-daemon -q :addons:mcp-server:assembleDebug

cp "addons/mcp-server/build/outputs/apk/debug/mcp-server-debug.apk" "$OUT_ABS/mcp-server-1.0.0.apk"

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

ext_dir = root / "addons" / "sample-extension"
ext_manifest = json.loads((ext_dir / "addon.json").read_text())
ext_version = ext_manifest["version"]
ext_name = f"sample-extension-{ext_version}.zip"
ext_zip = out / ext_name
with zipfile.ZipFile(ext_zip, "w", zipfile.ZIP_DEFLATED) as z:
    for p in sorted(ext_dir.rglob("*")):
        if p.is_file():
            z.write(p, p.relative_to(ext_dir).as_posix())

apk = out / "mcp-server-1.0.0.apk"

def meta(path):
    data = path.read_bytes()
    return hashlib.sha256(data).hexdigest(), len(data)

ext_sha, ext_size = meta(ext_zip)
apk_sha, apk_size = meta(apk)

repo = {
    "schema": 1,
    "name": "Jump Add-ons",
    "homepage": "https://github.com/mhs003/jump",
    "addons": [
        {
            "id": ext_manifest["id"],
            "name": ext_manifest["name"],
            "type": "extension",
            "description": ext_manifest.get("description", ""),
            "source": "https://github.com/mhs003/jump/tree/master/addons/sample-extension",
            "permissions": ext_manifest.get("permissions", []),
            "versions": [
                {
                    "version": ext_version,
                    "versionCode": ext_manifest.get("versionCode", 1),
                    "apiVersion": ext_manifest.get("apiVersion", 1),
                    "minJumpVersion": ext_manifest.get("minJumpVersion", "0.11.0"),
                    "url": base + ext_name,
                    "sha256": ext_sha,
                    "size": ext_size,
                    "permissions": ext_manifest.get("permissions", []),
                    "changelog": "Initial release",
                }
            ],
        },
        {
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
        },
    ],
}
(out / "repo.json").write_text(json.dumps(repo, indent=2) + "\n")
print(f"Wrote {out / 'repo.json'}")
print(f"  {ext_name}: {ext_size} bytes, sha256 {ext_sha}")
print(f"  mcp-server-1.0.0.apk: {apk_size} bytes, sha256 {apk_sha}")
PY
