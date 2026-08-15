#!/usr/bin/env bash
# One-command release: bump version -> build -> publish to internal testing.
#
# Usage:
#   ./scripts/release.sh              # bump patch (1.0.3 -> 1.0.4, code 4 -> 5) and publish
#   ./scripts/release.sh --major      # bump major (2.0.0)
#   ./scripts/release.sh --minor      # bump minor (1.1.0)
#   ./scripts/release.sh --dry-run    # show the new version without building
#
# Requirements (one-time setup, see docs/AUTOMATED_UPLOADS.md):
#   - app/play-service-account.json exists (gitignored)
#   - the service account is invited in Play Console with
#     "Release apps to testing tracks" on this app
set -euo pipefail

cd "$(dirname "$0")/.."   # project root

BUILD_FILE="app/build.gradle.kts"
BUMP_KIND="${1:-patch}"
DRY_RUN=false
if [ "${BUMP_KIND}" = "--dry-run" ]; then DRY_RUN=true; BUMP_KIND="patch"; fi

# Read current version
version_code=$(grep -oP 'versionCode\s*=\s*\K[0-9]+' "$BUILD_FILE")
version_name=$(grep -oP 'versionName\s*=\s*"\K[0-9.]+' "$BUILD_FILE")
IFS='.' read -r major minor patch <<< "$version_name"
echo "Current version: ${version_name} (code ${version_code})"

# Compute new version
case "$BUMP_KIND" in
  --major) major=$((major + 1)); minor=0; patch=0 ;;
  --minor) minor=$((minor + 1)); patch=0 ;;
  patch)   patch=$((patch + 1)) ;;
  *) echo "Unknown bump kind: $BUMP_KIND (use --major, --minor, patch, or --dry-run)" >&2; exit 1 ;;
esac
new_name="${major}.${minor}.${patch}"
new_code=$((version_code + 1))

echo "New version:     ${new_name} (code ${new_code})"
if [ "$DRY_RUN" = true ]; then echo "Dry run - not changing anything."; exit 0; fi

# Apply
sed -i "s/versionCode = ${version_code}/versionCode = ${new_code}/" "$BUILD_FILE"
sed -i "s/versionName = \"${version_name}\"/versionName = \"${new_name}\"/" "$BUILD_FILE"
echo "Updated ${BUILD_FILE}: versionCode ${version_code} -> ${new_code}, versionName ${version_name} -> ${new_name}"

# Publish
if [ ! -f "app/play-service-account.json" ]; then
  echo "ERROR: app/play-service-account.json not found - refusing to publish." >&2
  echo "See docs/AUTOMATED_UPLOADS.md for the one-time setup." >&2
  exit 1
fi

echo "Building and publishing to internal testing..."
./gradlew :app:publishReleaseBundle
echo "Published ${new_name} (code ${new_code}) to internal testing."
