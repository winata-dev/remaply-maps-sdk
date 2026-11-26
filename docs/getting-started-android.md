# Getting started on Android

Requirements: Android 8.0 (API 26) or later, Jetpack Compose, Kotlin 2.x, AGP 8.x, Java 11+.

## 1. Add the dependency

The SDK is published on [JitPack](https://jitpack.io/#winata-dev/remaply-maps-sdk). Add the
repository:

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

and the library:

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("com.github.winata-dev.remaply-maps-sdk:remaply-maps-android:0.1.0")
}
```

`remaply-maps-android` brings the Compose views and, with them, `remaply-maps-core` (search,
directions, navigation engine) and MapLibre Native. An app that only needs search and directions,
without a map, can depend on `remaply-maps-core` alone.

## 2. Set the API key

```kotlin
// app/build.gradle.kts
android {
    defaultConfig {
        manifestPlaceholders["REMAPLY_API_KEY"] = System.getenv("REMAPLY_API_KEY") ?: ""
    }
}
```

and set `REMAPLY_API_KEY` in your environment. To use `local.properties`, CI secrets or a key from
your backend, see [API key](api-key.md).

There is no initialization code: the SDK starts with your app.

## 3. Show the map

```kotlin
import com.remaply.maps.compose.RemaplyMap

@Composable
fun MapScreen() {
    RemaplyMap(modifier = Modifier.fillMaxSize())
}
```

With a marker and the user's position:

```kotlin
RemaplyMap(
    modifier = Modifier.fillMaxSize(),
    markers = listOf(MapMarker("cwm", LatLon(-18.1351, 178.4351), "CWM Hospital")),
    showUserLocation = true,          // needs location permission, see below
    onMarkerClick = { id -> /* ... */ },
)
```

More in [Map](map.md).

## 4. Navigate

```kotlin
import com.remaply.maps.compose.RemaplyNavigationView

var navigating by remember { mutableStateOf(false) }

if (navigating) {
    RemaplyNavigationView(
        destination = Waypoint("CWM Hospital", LatLon(-18.1351, 178.4351)),
        onExit = { navigating = false },
    )
}
```

`RemaplyNavigationView` fills its space and handles everything: location permission, the route from
the user's position, voice, the follow camera, rerouting and arrival. Show it as a full screen
(a destination in your navigation graph, or instead of your screen's content as above).

Try it without driving: `simulate = true` drives the route by itself. More in
[Navigation](navigation.md).

## Location permission

The SDK's manifest declares `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`.
`RemaplyNavigationView` asks for them when it needs them. For the blue dot on `RemaplyMap`
(`showUserLocation = true`), ask yourself, for example:

```kotlin
val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
LaunchedEffect(Unit) {
    launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
}
```

The SDK uses the platform `LocationManager`, so it needs no Google Play services.

## Search and directions without UI

```kotlin
val places = Remaply.search.search("hospital", near = LatLon(-18.1416, 178.4419), limit = 10)
val routes = Remaply.directions.route(listOf(start, places.first().location), TravelProfile.CAR, alternatives = 2)
```

These are `suspend` functions. More in [Search and directions](search-and-directions.md).

## Shrinking with R8

The SDK ships its R8 rules; there is nothing to add.

## Sample

[`samples/android`](../samples/android): a map with search, and navigation to the picked place.
