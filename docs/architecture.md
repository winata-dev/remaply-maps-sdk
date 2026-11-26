# Architecture

```
                 ┌──────────────────────────── remaply-maps-core (Kotlin Multiplatform) ─┐
                 │ Remaply          configuration, API key, entry points                │
                 │ api/             HTTP client for the Remaply Platform API (Ktor)       │
                 │ map/             style loading, map models (markers, routes, camera)   │
                 │ search/          /v1/search, /v1/reverse, SearchController             │
                 │ directions/      /v1/route, DirectionsController                        │
                 │ navigation/      RemaplyNavigator: route tracking, rerouting, voice     │
                 └───────────────┬───────────────────────────────────┬────────────────────┘
                                 │ Android AAR                       │ RemaplyCore.xcframework
              ┌──────────────────┴─────────────┐        ┌────────────┴──────────────────────┐
              │ remaply-maps-android (Compose) │        │ RemaplyMaps (SwiftUI, SwiftPM)     │
              │ RemaplyMap, RemaplyNavigation- │        │ RemaplyMapView, RemaplyNavigation- │
              │ View, location, text-to-speech │        │ View, RemaplySDK, Core Location,   │
              │ MapLibre Native Android        │        │ AVSpeech, MapLibre Native iOS      │
              └────────────────────────────────┘        └────────────────────────────────────┘
```

**Shared logic, native UI.** Everything that is not drawing (API calls, search and directions
state, the navigation engine, map style preparation, formatting) is Kotlin in `core/` and runs
unchanged on both platforms, tested once (`core/src/commonTest`). The map views and screens are
native: Jetpack Compose in `android/`, SwiftUI in `ios/Sources/RemaplyMaps`.

**One API key, found by itself.** `PlatformEnvironment` reads it from the Android manifest (filled
from the app's `REMAPLY_API_KEY` placeholder) or the iOS Info.plist / environment. On Android,
`RemaplyInitializer`, a no-op ContentProvider in the core's manifest, gives the SDK the application
context at startup, so apps write no setup code.

**The map's own requests.** MapLibre fetches tiles and sprites itself, outside the SDK's HTTP
client. Each platform installs MapLibre's process-wide HTTP hook once, which adds the key and app
identity headers to requests for the API host only, never to other hosts in the style.

**Style preparation** (`map/MapStyle.kt`): the style from the API, with its `remaply` source pointed
at the tiles of the API in use (keeping the tileset version), the sprite moved to that API, a
fallback font server when the style's fonts are unreachable, and hidden copies of the building-number
layers that show numbers one zoom level earlier, which the map switches on while navigating.

**Navigation** (`navigation/`): `RoutePath` indexes a route's line (distance along it, where each
step and leg starts); `RouteTracker` matches fixes to it and decides off-route and arrival;
`VoicePrompts` decides what to say when; `RemaplyNavigator` ties these together with rerouting and
simulation, and exposes one `NavigationState`. Routes come from `GET /v1/route` with steps.

**Threads.** The controllers run on the main thread (`Dispatchers.Main`) and publish their state as
`StateFlow` (Kotlin) or through `watch {}` callbacks (Swift).

## Repository

```
core/                      remaply-maps-core (KMP): commonMain, androidMain, iosMain, commonTest
android/                   remaply-maps-android: Compose views
ios/Sources/RemaplyMaps/   Swift package sources
Package.swift              Swift package (at the root, for SwiftPM)
samples/android, samples/ios
scripts/                   build-xcframework.sh, release.sh
jitpack.yml                Android publishing
docs/
```
