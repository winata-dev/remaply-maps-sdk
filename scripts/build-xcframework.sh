#!/usr/bin/env bash
# Builds the Kotlin core as RemaplyCore.xcframework (iOS devices and simulators), then:
#  - copies it to ios/Frameworks/, where Package.swift uses it for local development;
#  - zips it to build/release/RemaplyCore.xcframework.zip and prints its SwiftPM checksum,
#    for scripts/release.sh.
# Run from anywhere; needs macOS with Xcode.
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew :remaply-maps-core:assembleRemaplyCoreReleaseXCFramework --console=plain -q

built=core/build/XCFrameworks/release/RemaplyCore.xcframework
rm -rf ios/Frameworks && mkdir -p ios/Frameworks
cp -R "$built" ios/Frameworks/

mkdir -p build/release
rm -f build/release/RemaplyCore.xcframework.zip
# The zip's top level must be the .xcframework folder, as SwiftPM expects.
(cd core/build/XCFrameworks/release && zip -qry "$OLDPWD/build/release/RemaplyCore.xcframework.zip" RemaplyCore.xcframework)

checksum=$(swift package compute-checksum build/release/RemaplyCore.xcframework.zip)
echo "$checksum" > build/release/RemaplyCore.xcframework.zip.checksum
echo "RemaplyCore.xcframework -> ios/Frameworks/ and build/release/RemaplyCore.xcframework.zip"
echo "checksum: $checksum"
