# Navigation

## The navigation screen

`RemaplyNavigationView` is a complete turn-by-turn screen:

- a banner with the distance and road of the next turn, and the turn after it ("Then ↰ turn left in
  600 m");
- spoken instructions ("In 400 meters, turn right onto Milverton Road."), with a mute button;
- a camera that follows the user, tilted and turned along the road, with building numbers; moving the
  map shows a *Re-center* button;
- the current speed;
- automatic rerouting when the user leaves the route;
- stops on the way, and an arrival card;
- a sheet with the time left, distance and arrival time; its handle shows the list of turns ahead.

It keeps the screen on while shown.

### To a destination

```kotlin
// Android
RemaplyNavigationView(
    destination = Waypoint("CWM Hospital", LatLon(-18.1351, 178.4351)),
    profile = TravelProfile.CAR,
    onExit = { /* the user closed it */ },
    onArrive = { /* optional */ },
)
```

```swift
// iOS
RemaplyNavigationView(
    destination: Waypoint(name: "CWM Hospital", coordinate: hospital),
    profile: .car,
    onExit: { navigating = false },
    onArrive: { /* optional */ }
)
```

It asks for location permission if needed, waits for the first position, routes from there and
starts. If something fails (no permission, no route), it says so with *Try again* and *Close*.

### Along a route you picked

To navigate one of the alternatives you showed, pass it with its waypoints (the start, then the stops
and destination):

```kotlin
RemaplyNavigationView(route = routes[picked], waypoints = listOf(Waypoint("Start", start), destination), onExit = { ... })
```

```swift
RemaplyNavigationView(route: routes[picked], waypoints: [Waypoint(name: "Start", coordinate: start), destination], onExit: { ... })
```

### Simulation

`simulate = true` drives the route by itself, at the speeds the route expects, instead of following
GPS: for demos, screenshots and testing on emulators and simulators. With an `origin`, a simulated
drive needs no location permission at all:

```kotlin
RemaplyNavigationView(destination = destination, origin = LatLon(-18.1416, 178.4419), simulate = true, onExit = { ... })
```

The sheet shows *SIMULATED DRIVE* meanwhile.

### Presenting it

The view fills the space it gets. Show it full screen:

- Compose: a destination in your navigation graph, or in place of your screen's content.
- SwiftUI: `.fullScreenCover`.

Back (Android), the X button and *Done* after arriving all call `onExit`; remove the view then.

### Background

Navigation follows the user while the app is in the foreground. Guidance in the background (screen
off, another app open) is not supported yet.

## Your own navigation UI

The navigation engine works without the SDK's UI. `RemaplyNavigator` follows a route from location
fixes, works out the next turn and what is left, reroutes, and says when to speak:

```kotlin
val navigator = Remaply.createNavigator()
navigator.speechListener = { text -> textToSpeech.speak(text) }

navigator.start(route, waypoints, TravelProfile.CAR, simulate = false)
// For each GPS fix:
navigator.onLocation(LocationFix(lat, lon, accuracyM, courseDeg, speedMps, timestampMs))

navigator.state.collect { state ->
    state.status              // NAVIGATING, REROUTING, ARRIVED
    state.nextStep            // the next turn: instruction, maneuver, roadNames
    state.bannerTitle         // "Rewa Street", for a banner
    state.distanceToNextStepM
    state.thenStep            // the turn after it, and state.thenDistanceM
    state.distanceRemainingM; state.durationRemainingS
    state.puck                // where to draw the user (snapped to the road)
    state.remainingLine       // the route still to drive, for the map
    state.speedKmh; state.upcomingSteps; state.reachedStop; state.errorMessage
}

navigator.stop()      // end navigation
navigator.close()     // when done with the navigator
```

In Swift: `Remaply.shared.createNavigator()`, `navigator.watch { state in ... }`, and
`navigator.onLocation(fix:)`.

Feed it your best location source (fused location, a vehicle's GPS). `LocationFix` takes negative
values for unknown accuracy, course and speed. Draw with `RemaplyMap(puck = state.puck, follow =
true, navigating = true, routes = ...)`.

`RouteSimulator(route)` produces fixes along a route, if you want to simulate with your own UI.

### How it works

- Each fix is matched to the route line, preferring the road ahead and the direction of travel, so a
  route that comes back along the same road does not jump.
- The user is off the route after three fixes, over at least two seconds, further from it than
  about 40 m (25 m walking or cycling) plus the fix's accuracy. A new route is then requested from the
  user's position, at most every 8 seconds.
- Instructions are said once early (400 m before a turn when driving, 150 m cycling, 80 m walking,
  when there is room) and once just before it (about five seconds ahead at the current speed).
- Time left is the route's own durations for the steps ahead, scaled for the current step.
