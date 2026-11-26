# Changelog

All notable changes to the Remaply Maps SDK. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the SDK uses
[semantic versioning](https://semver.org).

## [Unreleased]

## [0.1.0] - 2026-11-26

First release, for Android (Jetpack Compose) and iOS (SwiftUI).

### Added

- `RemaplyMap` / `RemaplyMapView`: the Remaply map with markers, route lines, the user's position,
  camera focus and follow, and building numbers while navigating.
- `RemaplyNavigationView`: a complete turn-by-turn screen to a destination or along a route, with a
  maneuver banner and the turn after it, voice instructions, follow camera, speed, rerouting, stops,
  arrival, and simulated drives.
- Search (`Remaply.search`, `RemaplySDK.search`), nearby search, and a debounced `SearchController`.
- Directions (`Remaply.directions`, `RemaplySDK.routes`) with alternatives, stops and steps, and a
  `DirectionsController`.
- `RemaplyNavigator`: the navigation engine on its own, for custom UIs.
- The API key read from `REMAPLY_API_KEY` (Android manifest placeholder; iOS Info.plist or
  environment), and app identity headers for keys restricted to apps.
