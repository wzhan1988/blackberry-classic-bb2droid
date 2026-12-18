#!/bin/bash
# Verify the downloaded / generated resources without touching the phone.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
ok() { printf '  OK  %s\n' "$*"; }

echo "[1/6] ROM release zip"
( cd downloads && shasum -a 256 -c bb2droid-classic-0.2.2-testkeys-standard-test-keys.zip.sha256 >/dev/null )
ok "bb2droid 0.2.2 zip"

echo "[2/6] 10.3.3.3216 autoloader archive"
want="bae7cd04b5376e82aa85edbf915996e06d90cea3f6747cd99207b5354a3d57f8"
got="$(shasum -a 256 downloads/Z30_10.3.03.3216_STA100-1-2-3-4-5-6.7z | awk '{print $1}')"
[ "$got" = "$want" ] || { echo "  FIRMWARE SHA256 MISMATCH: $got" >&2; exit 1; }
ok "Z30/Classic/Leap 10.3.3.3216 7z"

echo "[3/6] extracted release files"
( cd bb2droid-0.2.2-testkeys-standard-test-keys && shasum -a 256 -c SHA256SUMS >/dev/null )
ok "SHA256SUMS"

echo "[4/6] GPU driver in installer cache"
ROOT="$ROOT" python3 - <<'PY'
import os, sys
root = os.environ['ROOT']
sys.path.insert(0, os.path.join(root, 'bb2droid-0.2.2-testkeys-standard-test-keys', 'installer'))
from lib import gpudriver
files = gpudriver.cached(os.path.join(root, 'bb2droid-config', 'cache'))
if not files:
    raise SystemExit('  GPU DRIVER CACHE MISSING OR WRONG')
print('  OK  %d GPU driver files' % len(files))
PY

echo "[5/6] own root SSH key in AutoRoot patchdata"
config="$ROOT/bb2droid-config/config"
[ "$(stat -f %Lp "$config")" = "600" ] || { echo "  config is not mode 600" >&2; exit 1; }
pub="$(cut -d' ' -f2 "$ROOT/keys/bb10_root_rsa.pub")"
grep -qF "$pub" "$ROOT/bb10-macos-guide/bb10-root/patchdata/var/etc/ssh/authorized_keys2"
ok "authorized_keys2 has the new key"

echo "[6/6] root images and SQC100-1 loader"
BASE="$ROOT/bb10-macos-guide/bb10-root/build/Z30_10.3.03.3216_STA100-1-2-3-4-5-6"
for f in "$BASE.0.unsigned" "$BASE.0.signed" "$BASE.1.signed" \
         "$ROOT/bb10-macos-guide/bb10-root/myloaders/loader_9600270A-00.bin" \
         "$ROOT/bb10-macos-guide/bb10-root/myloaders/loader_9C00270A-00.bin"; do
    [ -s "$f" ] || { echo "  MISSING: $f" >&2; exit 1; }
done
ok "patched OS, stock OS, radio and loaders for SQC100-1 / SQC100-5"

echo "All checks passed."
