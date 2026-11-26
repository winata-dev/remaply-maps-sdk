# Releasing

For the people who maintain the SDK. App developers only need the
[getting started guides](../README.md#documentation).

Both platforms are released together, from one git tag:

```
scripts/release.sh 0.2.0
  ├─ builds RemaplyCore.xcframework.zip and writes its checksum into Package.swift
  ├─ commits, tags 0.2.0, pushes
  ├─ creates the GitHub release 0.2.0 with the zip attached ─► SwiftPM (iOS)
  └─ asks JitPack to build the tag ─────────────────────────► Gradle (Android)
```

There is no artifact repository to run and no signing keys.

## Requirements

- macOS with Xcode (to build the iOS framework), JDK 17, the Android SDK.
- [`gh`](https://cli.github.com), signed in with push access to the repository.
- A clean working tree on `main`.

## Versioning

[Semantic versioning](https://semver.org), tags **without** a `v` (`0.2.0`), because SwiftPM resolves
plain version tags. Pre-releases: `0.2.0-beta.1` (marked as pre-release on GitHub; SwiftPM does not
pick them for `from:` requirements).

Before 1.0.0, a minor version (0.x.0) may change the API.

## Releasing a version

1. Make sure CI is green on `main`.
2. In `CHANGELOG.md`, move the *Unreleased* entries under `## [0.2.0] - YYYY-MM-DD`.
3. If the install snippets in `README.md` and `docs/getting-started-*.md` should show the new version,
   update them.
4. Run:

   ```bash
   scripts/release.sh 0.2.0
   ```

   It sets `sdkVersion` in `gradle.properties`, builds and tests, builds the iOS framework, writes
   `coreVersion` and `coreChecksum` in `Package.swift`, commits, tags, pushes, creates the GitHub
   release with `RemaplyCore.xcframework.zip`, and triggers the JitPack build.

5. Check:
   - JitPack: https://jitpack.io/#winata-dev/remaply-maps-sdk shows the tag with a green build.
   - SwiftPM: a new project can add the package at the new version.

## If something goes wrong

- **JitPack build failed:** open the log from the JitPack page. Fix on `main`, then release a new
  patch version; JitPack caches each tag's result.
- **Wrong checksum in Package.swift:** never replace the zip of a published release (SwiftPM caches
  checksums). Release a new patch version.

## Local development

- Android: open the repository in Android Studio; `sample` uses the libraries from source.
- iOS: `scripts/build-xcframework.sh` builds the core into `ios/Frameworks/` (git-ignored);
  `Package.swift` uses that copy instead of the released one whenever it exists. Rebuild it after
  changing Kotlin code. Delete `ios/Frameworks/` to test against the released binary.
- Tests: `./gradlew :remaply-maps-core:testDebugUnitTest` (and `iosSimulatorArm64Test` for the iOS
  side of the core).
