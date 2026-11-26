# Getting started on iOS

Requirements: iOS 16 or later, SwiftUI, Xcode 16 or later.

## 1. Add the package

In Xcode: *File › Add Package Dependencies…*, enter

```
https://github.com/winata-dev/remaply-maps-sdk
```

choose *Up to Next Major Version* from `0.1.0`, and add the **RemaplyMaps** product to your app
target. In a `Package.swift`:

```swift
dependencies: [
    .package(url: "https://github.com/winata-dev/remaply-maps-sdk", from: "0.1.0"),
],
targets: [
    .target(name: "MyApp", dependencies: [.product(name: "RemaplyMaps", package: "remaply-maps-sdk")]),
]
```

The package brings MapLibre Native and the SDK's core (`RemaplyCore`, downloaded as a binary from the
GitHub release). `import RemaplyMaps` gives you everything, including `CoreLocation`.

## 2. Set the API key

Add to your app's **Info.plist**:

```xml
<key>REMAPLY_API_KEY</key>
<string>$(REMAPLY_API_KEY)</string>
```

and define `REMAPLY_API_KEY` as a build setting, for example in a git-ignored `Secrets.xcconfig`:

```
REMAPLY_API_KEY = rmp_pk_live_...
```

There is no initialization code. Details and alternatives in [API key](api-key.md).

## 3. Show the map

```swift
import RemaplyMaps
import SwiftUI

struct MapScreen: View {
    var body: some View {
        RemaplyMapView()
            .ignoresSafeArea()
    }
}
```

With a marker and the user's position:

```swift
RemaplyMapView(
    markers: [MapMarker(id: "cwm", coordinate: .init(latitude: -18.1351, longitude: 178.4351), title: "CWM Hospital")],
    showsUserLocation: true,
    onMarkerTap: { id in /* ... */ }
)
.ignoresSafeArea()
.onAppear { RemaplySDK.requestLocationPermission() }
```

More in [Map](map.md).

## 4. Navigate

Add to **Info.plist** (navigation needs the user's location):

```xml
<key>NSLocationWhenInUseUsageDescription</key>
<string>Your location is used for turn-by-turn navigation.</string>
```

then:

```swift
@State private var navigating = false

Button("Navigate") { navigating = true }
    .fullScreenCover(isPresented: $navigating) {
        RemaplyNavigationView(
            destination: Waypoint(name: "CWM Hospital", coordinate: .init(latitude: -18.1351, longitude: 178.4351)),
            onExit: { navigating = false }
        )
    }
```

`RemaplyNavigationView` handles location permission, the route from the user's position, voice,
the follow camera, rerouting and arrival. Try it without driving: `simulate: true`. More in
[Navigation](navigation.md).

## Search and directions without UI

```swift
let places = try await RemaplySDK.search("hospital", near: userCoordinate)
let routes = try await RemaplySDK.routes(from: userCoordinate, to: places[0].location.coordinate)
```

More in [Search and directions](search-and-directions.md).

## Working with Kotlin types

The core is written in Kotlin and exposed to Swift. A few things look different from plain Swift:

- Types like `Place`, `Route` and `LatLon` are classes. `LatLon` converts with `.coordinate` and
  `LatLon(coordinate)`.
- Optional numbers are `KotlinDouble?`/`KotlinInt?` (use `.doubleValue`/`.intValue`); `Int`
  parameters of the Kotlin API are `Int32`. The `RemaplySDK` helpers take Swift types.
- Enums are classes with lower-case cases: `TravelProfile.car`, `Maneuver.right`.
- The full Kotlin API is under `Remaply.shared`, e.g. `Remaply.shared.createNavigator()`.

## Sample

[`samples/ios`](../samples/ios): a map with search, and navigation to the picked place.
