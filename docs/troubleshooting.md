# Troubleshooting

## The map says "The Remaply API key is missing"

The SDK found no key. See [API key](api-key.md):

- **Android:** `manifestPlaceholders["REMAPLY_API_KEY"]` is empty. Android Studio may not see a
  variable set in your shell; use `local.properties`, or start Android Studio from that shell.
- **iOS:** Info.plist has no `REMAPLY_API_KEY`, or its `$(REMAPLY_API_KEY)` is not defined as a
  build setting. Check the built app's Info.plist (*Products › Show Build Folder*).

## Android build: "requires a placeholder substitution but no value for <REMAPLY_API_KEY>"

Add `manifestPlaceholders["REMAPLY_API_KEY"] = ...` to `defaultConfig` in your app's
`build.gradle.kts` (it may be `""` if you call `Remaply.configure` in code).

## "The Remaply API key is not valid" / "not allowed to use the API key"

- *Not valid* (`invalid_api_key`): the key is mistyped, revoked, or from another environment.
- *Not allowed* (`api_key_restricted`): the key is restricted to apps and this one is not allowed.
  On Android, the certificate SHA-1 differs between debug and release builds (and Play App Signing);
  allow each. On iOS, check the bundle id.

## "The API key needs the styles and tiles scopes" / "has no search scope" / "no routing scope"

Add the scope to the key in Remaply Console: `styles` and `tiles` for the map, `search` and `geocode`
for search, `routing` for directions and navigation.

## The map is empty or has no labels

- Check the device's internet connection.
- No labels: the font server could not be reached; the SDK falls back to another one automatically,
  so this is usually the network.
- Your app sets MapLibre's HTTP hook itself (see [Map](map.md#maplibres-network-client)).

## Unresolved dependency on Android

- Add `maven("https://jitpack.io")` to the repositories in `settings.gradle.kts`.
- The first request for a new version makes JitPack build it, which can take a few minutes; Gradle
  may time out once. Build again, or open
  `https://jitpack.io/#winata-dev/remaply-maps-sdk` to see the build.

## Swift Package Manager cannot fetch RemaplyCore

The core is a binary attached to the GitHub release of the version. Check that the version you
picked exists under *Releases* on GitHub, then *File › Packages › Reset Package Caches* in Xcode.

## No blue dot

The map shows the user's position only with location permission, and does not ask for it. Request
it (Android: `ACCESS_FINE_LOCATION`; iOS: `RemaplySDK.requestLocationPermission()` with
`NSLocationWhenInUseUsageDescription`). On emulators and simulators, set a location first.

## Navigation says "You have arrived" right away

The start and the destination are the same place: with `simulate` and an `origin`, check the origin.

## No voice

- The navigation screen's speaker button is muted, or the device's media volume is down.
- Android emulator: started with `-no-audio`.
- Android: no text-to-speech engine, or no English voice installed (*Settings › System › Languages ›
  Text-to-speech*).

## Still stuck

Open an issue at https://github.com/winata-dev/remaply-maps-sdk/issues with the SDK version
(`Remaply.version`), the platform, and what you see.
