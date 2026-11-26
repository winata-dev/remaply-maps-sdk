# Search and directions

The SDK's core calls the Remaply Platform API for you. Every function below needs a configured
[API key](api-key.md). Errors are `RemaplyApiException`s with a stable `code` (see the end).

## Search places

```kotlin
// Android: suspend functions on Remaply.search
val places: List<Place> = Remaply.search.search("hospital", near = LatLon(-18.1416, 178.4419), limit = 10)
```

```swift
// iOS
let places = try await RemaplySDK.search("hospital", near: coordinate, limit: 10)
```

Results come nearest to `near` first when it is given; pass the user's position or the map centre.
A `Place` has `id`, `name`, `category`, `location`, `address`, `formattedAddress`,
`formattedCategory`, `distanceM` (from `near`), `phone`, `website`, `brand`, `isVerified` and
`virtualAddressCode`.

### Nearby search

Places of some categories around a point (Overture category codes; a category also matches its
children, e.g. `hospital` matches clinics):

```kotlin
val fuel = Remaply.search.nearby(LatLon(-18.1416, 178.4419), listOf("gas_station"), radiusM = 2000, limit = 10)
```

```swift
let fuel = try await RemaplySDK.nearby(coordinate, categories: ["gas_station"], radiusMeters: 2000)
```

`NearbyCategories.all` lists ready-made categories (restaurants, cafes, hotels, ATMs, gas stations,
pharmacies, health).

### A search box

`SearchController` holds a search box's state: debounced search as the user types, biased to the map
centre, and nearby search.

```kotlin
val search = remember { Remaply.createSearchController(limit = 8) }
DisposableEffect(search) { onDispose { search.close() } }
val state by search.state.collectAsState()

TextField(value = state.text, onValueChange = search::setText)
// state.results, state.isFetching, state.errorMessage (copy fit for users)

RemaplyMap(onCameraIdle = { search.setMapCenter(it.center) })
```

In Swift, observe it with `controller.watch { state in ... }` and cancel the returned watcher when
done.

## Routes

```kotlin
val routes: List<Route> = Remaply.directions.route(
    points = listOf(start, stop, destination),   // 2 to 10 points, in order
    profile = TravelProfile.CAR,                 // CAR, MOTORCYCLE, FOOT, BICYCLE, TRUCK
    alternatives = 0,                            // 0–2 other routes, only for 2 points
)
```

```swift
let routes = try await RemaplySDK.routes(from: start, to: destination, via: [stop], profile: .car)
```

The best route comes first. A `Route` has `distanceM`, `durationS`, `points` (its line, for
`MapRoute`), `mainRoad` (for "via Queens Road") and `legs`, one per pair of points, each with
turn-by-turn `steps`: `instruction` ("Turn right onto Rewa Street."), `type`, `maneuver` (for an
icon), `distanceM`, `durationS`, `roadNames` and `location`.

Instructions are in English. `Format.duration(seconds)` and `Format.distance(meters)` give
"1 h 2 min" and "1.2 km".

### A directions panel

`DirectionsController` holds the state of a directions panel: start, stops and destination, the
travel profile, the routes for them (fetched whenever the trip is complete), the picked route, and
filling a point from a map tap. Create it with `Remaply.createDirectionsController()`.

## Errors

| `code` | Meaning |
|---|---|
| `missing_api_key` | No key found, see [API key](api-key.md) |
| `invalid_api_key` | The key does not exist or was revoked |
| `api_key_restricted` | The key is restricted to other apps |
| `scope_not_allowed` | The key lacks the scope for this call |
| `route_not_found` | No road connects the points for this profile |
| `point_not_on_road` | A point is too far from a road |
| `route_too_long` | Too long for this profile |
| `search_unavailable`, `routing_unavailable` | Try again later |

Android: `catch (e: RemaplyApiException)`, then `e.code` and `e.userMessage`. iOS:
`RemaplySDK.message(for: error)` gives copy fit for users. Network failures are thrown as the
platform's own errors.
