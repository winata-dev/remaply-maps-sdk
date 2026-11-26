# Remaply Maps SDK

Maps, place search, directions and turn-by-turn navigation for **Android** and **iOS**, on the
[Remaply](https://remaply.com) map. Add the SDK, set `REMAPLY_API_KEY`, and show a map or start
navigation in a few lines.

```kotlin
// Android (Jetpack Compose)
RemaplyMap(modifier = Modifier.fillMaxSize(), showUserLocation = true)

RemaplyNavigationView(
    destination = Waypoint("CWM Hospital", LatLon(-18.1351, 178.4351)),
    onExit = { /* close the screen */ },
)
```

```swift
// iOS (SwiftUI)
RemaplyMapView(showsUserLocation: true)

RemaplyNavigationView(
    destination: Waypoint(name: "CWM Hospital", coordinate: .init(latitude: -18.1351, longitude: 178.4351)),
    onExit: { /* close the screen */ }
)
```

## What's included

| | |
|---|---|
| **Map** | The Remaply map style and vector tiles (roads, buildings, building numbers, places), with markers, route lines, the user's position and camera control |
| **Search** | Places and addresses as you type, biased to a location; nearby search by category |
| **Directions** | Routes for car, motorcycle, walking, cycling and truck, with alternatives, stops and turn-by-turn steps |
| **Navigation** | A complete navigation screen: maneuver banner with the next road and the turn after it, spoken instructions, a camera that follows the user, speed, automatic rerouting, multi-stop trips, arrival. Or the navigation engine alone, to build your own UI |
| **Simulation** | Drive any route without GPS, for demos and testing |

The map, search, directions and navigation logic is written once in Kotlin Multiplatform and shared
by both platforms; the UI is native (Jetpack Compose and SwiftUI) on top of MapLibre Native.

## Install

You need a **publishable** Remaply API key (`rmp_pk_...`) from Remaply Console with the `tiles`,
`styles`, `search`, `geocode` and `routing` scopes.

### Android

Android 8.0 (API 26) or later, Jetpack Compose.

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

```kotlin
// app/build.gradle.kts
android {
    defaultConfig {
        // The SDK reads its key from here. Set REMAPLY_API_KEY in your environment.
        manifestPlaceholders["REMAPLY_API_KEY"] = System.getenv("REMAPLY_API_KEY") ?: ""
    }
}

dependencies {
    implementation("com.github.winata-dev.remaply-maps-sdk:remaply-maps-android:0.1.0")
}
```

That is all the setup: the SDK starts with your app. See
[Getting started on Android](docs/getting-started-android.md).

### iOS

iOS 16 or later, SwiftUI. In Xcode: *File › Add Package Dependencies…*, enter
`https://github.com/winata-dev/remaply-maps-sdk` and add the **RemaplyMaps** product.

Then add the key to your app's **Info.plist**:

```xml
<key>REMAPLY_API_KEY</key>
<string>$(REMAPLY_API_KEY)</string>
<key>NSLocationWhenInUseUsageDescription</key>
<string>Your location is shown on the map and used for navigation.</string>
```

and set `REMAPLY_API_KEY` as a build setting (or in an `.xcconfig`). See
[Getting started on iOS](docs/getting-started-ios.md).

## Documentation

- [API key](docs/api-key.md): where the SDK finds it, keeping it out of git, restricting it to your app
- [Getting started on Android](docs/getting-started-android.md)
- [Getting started on iOS](docs/getting-started-ios.md)
- [Map](docs/map.md): markers, routes, the user's position, the camera, your own style
- [Search and directions](docs/search-and-directions.md)
- [Navigation](docs/navigation.md): the navigation screen, simulation, building your own UI
- [Troubleshooting](docs/troubleshooting.md)
- [Architecture](docs/architecture.md): how the SDK is built
- [Releasing](docs/releasing.md): for maintainers

## Samples

- **Android:** [`samples/android`](samples/android). Put `REMAPLY_API_KEY=rmp_pk_...` in
  `local.properties` at the repository root, open the repository in Android Studio and run `sample`.
- **iOS:** [`samples/ios`](samples/ios). Copy `Configuration/Secrets.example.xcconfig` to
  `Configuration/Secrets.xcconfig` and set your key, run `scripts/build-xcframework.sh` once, then
  open `RemaplyMapsSample.xcodeproj` and run.

Both show a map with place search, and navigation (real or simulated) to the place you pick.

## License

[Apache-2.0](LICENSE). Map data © Remaply, © Overture Maps Foundation, © OpenStreetMap contributors,
© ESA WorldCover. The map keeps its attribution button visible; do not hide it.
