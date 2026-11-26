@_exported import CoreLocation
import Foundation
@_exported import RemaplyCore

/// Swift entry point of the Remaply Maps SDK.
///
/// The SDK finds its API key by itself: `REMAPLY_API_KEY` in your app's Info.plist, else in the
/// environment (an Xcode scheme variable, handy while developing). Call ``configure(apiKey:)`` only to
/// set the key in code instead. See docs/api-key.md.
///
/// ```swift
/// let places = try await RemaplySDK.search("hospital", near: userLocation)
/// let routes = try await RemaplySDK.routes(from: start, to: places[0].location.coordinate)
/// ```
///
/// Everything else in the core is available too, through `Remaply.shared` (Kotlin API).
public enum RemaplySDK {
    /// The SDK version, e.g. `0.1.0`.
    public static var version: String { Remaply.shared.version }

    /// Use `apiKey` (a publishable `rmp_pk_...` key) instead of the one from Info.plist.
    public static func configure(apiKey: String) {
        Remaply.shared.configure(apiKey: apiKey)
    }

    /// Use `apiKey` with another Remaply API, such as a staging environment.
    public static func configure(apiKey: String, apiBaseURL: URL) {
        Remaply.shared.configure(apiKey: apiKey, apiBaseUrl: apiBaseURL.absoluteString)
    }

    /// True when an API key was found or set.
    public static var isConfigured: Bool { Remaply.shared.isConfigured }

    /// A MapLibre style file to show instead of Remaply's default style. It needs a vector source
    /// named `remaply`. Nil: the default style. Set it before the first map appears.
    public static var mapStyleURL: URL? {
        get { URL(string: Remaply.shared.mapStyleUrl) }
        set { Remaply.shared.mapStyleUrl = newValue?.absoluteString ?? "" }
    }

    /// Places matching `query`, nearest to `near` first when given.
    @MainActor
    public static func search(_ query: String, near: CLLocationCoordinate2D? = nil, limit: Int = 10) async throws -> [Place] {
        try await Remaply.shared.search.search(query: query, near: near.map(LatLon.init), limit: Int32(limit))
    }

    /// Places of `categories` (e.g. `["hospital"]`, `["gas_station"]`) around a point, nearest first.
    @MainActor
    public static func nearby(
        _ coordinate: CLLocationCoordinate2D,
        categories: [String],
        radiusMeters: Int = 1000,
        limit: Int = 10
    ) async throws -> [Place] {
        try await Remaply.shared.search.nearby(
            near: LatLon(coordinate),
            categories: categories,
            radiusM: Int32(radiusMeters),
            limit: Int32(limit)
        )
    }

    /// Routes from `origin` through `stops` to `destination`, the best first. `alternatives` (0–2)
    /// only applies without stops.
    @MainActor
    public static func routes(
        from origin: CLLocationCoordinate2D,
        to destination: CLLocationCoordinate2D,
        via stops: [CLLocationCoordinate2D] = [],
        profile: TravelProfile = .car,
        alternatives: Int = 0
    ) async throws -> [Route] {
        let points = ([origin] + stops + [destination]).map(LatLon.init)
        return try await Remaply.shared.directions.route(points: points, profile: profile, alternatives: Int32(alternatives))
    }

    /// Ask for "when in use" location permission, if not asked yet: for the blue dot of
    /// ``RemaplyMapView`` (`showsUserLocation`). ``RemaplyNavigationView`` asks by itself. The app's
    /// Info.plist needs `NSLocationWhenInUseUsageDescription`.
    @MainActor
    public static func requestLocationPermission() {
        if permissionManager.authorizationStatus == .notDetermined {
            permissionManager.requestWhenInUseAuthorization()
        }
    }

    @MainActor private static let permissionManager = CLLocationManager()

    /// Copy fit to show a user for an error thrown by the SDK.
    public static func message(for error: Error) -> String {
        if let api = (error as NSError).userInfo["KotlinException"] as? RemaplyApiException {
            return api.userMessage
        }
        return error.localizedDescription
    }
}

public extension MapMarker {
    /// A pin at `coordinate`. The `active` one is drawn red, on top of the others.
    convenience init(id: String, coordinate: CLLocationCoordinate2D, title: String? = nil, active: Bool = false) {
        self.init(id: id, location: LatLon(coordinate), label: title, active: active, variant: .pin)
    }
}

public extension MapRoute {
    /// The line of `route`. The `active` one is drawn blue, the others grey behind it.
    convenience init(id: String, route: Route, active: Bool = true) {
        self.init(id: id, points: route.points, active: active)
    }
}

public extension Waypoint {
    /// A destination or stop at `coordinate`, shown as `name`.
    convenience init(name: String, coordinate: CLLocationCoordinate2D) {
        self.init(label: name, location: LatLon(coordinate))
    }
}
