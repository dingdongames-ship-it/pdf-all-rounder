#!/usr/bin/env bash
# ───────────────────────────────────────────────────────────
# fetch_pdfium.sh
# Downloads prebuilt PDFium shared libraries for all target ABIs.
#
# Source:  https://github.com/bblanchon/pdfium-binaries
# Version: r26 (consistent with NDK r26+)
# ───────────────────────────────────────────────────────────
set -euo pipefail

BASE_URL="https://github.com/bblanchon/pdfium-binaries/releases/latest/download"
OUT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/pdfium"

# Map Android ABI dir names to pdfium-binaries asset suffixes.
#   arm64-v8a    → arm64
#   armeabi-v7a  → arm
#   x86_64       → x64
ABI_ASSETS=(
    "arm64-v8a:arm64"
    "armeabi-v7a:arm"
    "x86_64:x64"
)

echo "📥 Downloading PDFium prebuilt libraries..."
for entry in "${ABI_ASSETS[@]}"; do
    abi="${entry%%:*}"
    asset="${entry##*:}"
    mkdir -p "$OUT_DIR/$abi"
    url="$BASE_URL/pdfium-android-$asset.tgz"
    echo "   → $abi (pdfium-android-$asset.tgz)"
    # Windows (schannel) may fail CRYPT_E_NO_REVOCATION_CHECK — skip revocation check.
    curl -fsSL --ssl-no-revoke "$url" -o /tmp/pdfium-$abi.tgz
    tar -xzf /tmp/pdfium-$abi.tgz -C "$OUT_DIR/$abi" --strip-components=1
    # Verify the .so is in place (before deleting the archive)
    if [ -f "$OUT_DIR/$abi/libpdfium.so" ]; then
        echo "     ✅ libpdfium.so ($(du -h "$OUT_DIR/$abi/libpdfium.so" | cut -f1))"
    else
        echo "     ⚠️  libpdfium.so not found — listing archive contents:"
        tar -tzf /tmp/pdfium-$abi.tgz 2>/dev/null || true
    fi
    rm /tmp/pdfium-$abi.tgz
done

echo "✅ Done. PDFium binaries placed under $OUT_DIR"
