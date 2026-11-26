#!/usr/bin/env bash
# Releases the SDK for Android and iOS from one tag. See docs/releasing.md.
#
#   scripts/release.sh 0.2.0
#
# Needs macOS with Xcode, JDK 17, the Android SDK, and `gh` signed in with push access.
set -euo pipefail
cd "$(dirname "$0")/.."

version="${1:?usage: scripts/release.sh <version>, e.g. 0.2.0}"
repo="winata-dev/remaply-maps-sdk"

if [[ ! "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.]+)?$ ]]; then
  echo "Version must look like 1.2.3 or 1.2.3-beta.1 (no 'v')." >&2; exit 1
fi
if [[ -n "$(git status --porcelain)" ]]; then
  echo "The working tree has changes. Commit or stash them first." >&2; exit 1
fi
if [[ "$(git rev-parse --abbrev-ref HEAD)" != "main" ]]; then
  echo "Release from main." >&2; exit 1
fi
git fetch --tags origin
if git rev-parse "$version" >/dev/null 2>&1; then
  echo "Tag $version already exists." >&2; exit 1
fi

echo "==> Version $version"
sed -i '' -E "s/^sdkVersion=.*/sdkVersion=$version/" gradle.properties

echo "==> Tests and Android build"
./gradlew :remaply-maps-core:testDebugUnitTest :remaply-maps-android:assembleRelease --console=plain -q

echo "==> iOS framework"
scripts/build-xcframework.sh
checksum="$(cat build/release/RemaplyCore.xcframework.zip.checksum)"
sed -i '' -E "s/^let coreVersion = \".*\"/let coreVersion = \"$version\"/" Package.swift
sed -i '' -E "s/^let coreChecksum = \".*\"/let coreChecksum = \"$checksum\"/" Package.swift

echo "==> Commit, tag, push"
git add gradle.properties Package.swift
# RELEASE_COMMIT_TRAILER: optional extra paragraph for the commit message (e.g. a Co-Authored-By line).
git commit -m "Release $version" ${RELEASE_COMMIT_TRAILER:+-m "$RELEASE_COMMIT_TRAILER"}
git tag "$version"
git push origin main
git push origin "$version"

echo "==> GitHub release"
notes="$(awk -v v="$version" '$0 ~ "^## \\[" v "\\]" {on=1; next} /^## \[/ {on=0} on' CHANGELOG.md)"
[[ -n "$notes" ]] || notes="Release $version."
prerelease=()
[[ "$version" == *-* ]] && prerelease=(--prerelease)
gh release create "$version" build/release/RemaplyCore.xcframework.zip \
  --repo "$repo" --title "$version" --notes "$notes" ${prerelease[@]+"${prerelease[@]}"}

echo "==> JitPack (builds the Android libraries on first request; may take a few minutes)"
curl -s -o /dev/null -w "JitPack: HTTP %{http_code}\n" --max-time 900 \
  "https://jitpack.io/com/github/winata-dev/remaply-maps-sdk/remaply-maps-android/$version/remaply-maps-android-$version.pom" || true

echo
echo "Released $version."
echo "  Android: com.github.winata-dev.remaply-maps-sdk:remaply-maps-android:$version  (https://jitpack.io/#$repo)"
echo "  iOS:     https://github.com/$repo  from: \"$version\""
