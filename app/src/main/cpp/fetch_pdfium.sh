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
        # AGP packages native libs from src/main/jniLibs/<ABI>/ — the CMake
        # IMPORTED copy is linked but never shipped, so mirror it there too.
        JNI_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/../../main/jniLibs/$abi"
        mkdir -p "$JNI_DIR"
        cp "$OUT_DIR/$abi/libpdfium.so" "$JNI_DIR/libpdfium.so"
        echo "     📦 mirrored to jniLibs/$abi/libpdfium.so"
    else
        echo "     ⚠️  libpdfium.so not found — listing archive contents:"
        tar -tzf /tmp/pdfium-$abi.tgz 2>/dev/null || true
    fi
    rm /tmp/pdfium-$abi.tgz
done

echo "✅ Done. PDFium binaries placed under $OUT_DIR"
