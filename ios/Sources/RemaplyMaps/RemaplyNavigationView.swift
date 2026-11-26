import CoreLocation
import RemaplyCore
import SwiftUI

/// A full-screen turn-by-turn navigation screen: maneuver banner, voice instructions, a camera that
/// follows the user, automatic rerouting and an arrival card.
///
/// ```swift
/// .fullScreenCover(isPresented: $navigating) {
///     RemaplyNavigationView(
///         destination: Waypoint(name: "CWM Hospital", coordinate: hospital),
///         onExit: { navigating = false }
///     )
/// }
/// ```
///
/// The app needs `NSLocationWhenInUseUsageDescription` in Info.plist (except for simulated drives
/// with an `origin`). The view asks for permission when needed.
public struct RemaplyNavigationView: View {
    @StateObject private var model: NavigationModel

    /// Navigate to `destination`, routing from the user's position (or `origin`).
    ///
    /// - Parameters:
    ///   - origin: start here instead of the user's position. With `simulate`, no location permission
    ///     is needed at all.
    ///   - simulate: drive the route by itself instead of following GPS: for demos and testing.
    ///   - onExit: the user closed navigation (the X button, or Done after arriving).
    ///   - onArrive: the user reached `destination`.
    public init(
        destination: Waypoint,
        origin: CLLocationCoordinate2D? = nil,
        profile: TravelProfile = .car,
        simulate: Bool = false,
        onExit: @escaping () -> Void,
        onArrive: (() -> Void)? = nil
    ) {
        _model = StateObject(wrappedValue: NavigationModel(
            plan: .destination(destination, origin: origin.map(LatLon.init)),
            profile: profile,
            simulate: simulate,
            onExit: onExit,
            onArrive: onArrive
        ))
    }

    /// Navigate along `route`, for example one picked from ``RemaplySDK/routes(from:to:via:profile:alternatives:)``.
    /// `waypoints` are the start, then the stops and destination of the route, in order.
    public init(
        route: Route,
        waypoints: [Waypoint],
        profile: TravelProfile = .car,
        simulate: Bool = false,
        onExit: @escaping () -> Void,
        onArrive: (() -> Void)? = nil
    ) {
        _model = StateObject(wrappedValue: NavigationModel(
            plan: .route(route, waypoints: waypoints),
            profile: profile,
            simulate: simulate,
            onExit: onExit,
            onArrive: onArrive
        ))
    }

    @StateObject private var style = MapStyleModel()
    @State private var topInset: CGFloat = 0
    @State private var bottomPanelTop: CGFloat = 0
    @State private var mapHeight: CGFloat = 0

    public var body: some View {
        let state = model.state
        let arrived = state.status == .arrived
        ZStack {
            MapRepresentable(
                styleJSON: style.state.styleJson,
                markers: markers(state),
                routes: state.remainingLine.count >= 2 ? [MapRoute(id: "navigation", points: state.remainingLine, active: true)] : [],
                puck: state.puck,
                follow: model.following && state.puck != nil,
                navigating: true,
                insets: UIEdgeInsets(top: topInset, left: 0, bottom: max(0, mapHeight - bottomPanelTop), right: 0),
                onUserGesture: { if !arrived { model.following = false } }
            )
            .ignoresSafeArea()
            .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).maxY } action: { mapHeight = $0 }

            switch model.setup {
            case .ready:
                VStack(spacing: 0) {
                    ManeuverBanner(state: state)
                        .overlay(alignment: .bottomTrailing) {
                            if !arrived {
                                // Just below the banner: the button's height plus a gap.
                                MapRoundButton(
                                    symbol: state.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill",
                                    label: state.isMuted ? "Unmute" : "Mute"
                                ) { model.setMuted(!state.isMuted) }
                                    .padding(.trailing, 16)
                                    .offset(y: 58 + 16)
                            }
                        }
                        .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).maxY } action: { topInset = $0 }
                    Spacer(minLength: 0)
                    NavigationSheet(state: state, onExit: model.exit)
                        .overlay(alignment: .top) {
                            if !arrived {
                                // On top of the sheet: the badge's height plus a gap above its top edge.
                                HStack(alignment: .bottom) {
                                    if state.speedKmh >= 0 { SpeedBadge(speedKmh: state.speedKmh) }
                                    Spacer()
                                    if !model.following { RecenterButton { model.following = true } }
                                }
                                .padding(.horizontal, 12)
                                .frame(height: 88, alignment: .bottom)
                                .offset(y: -(88 + 16))
                            }
                        }
                        .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).minY } action: { bottomPanelTop = $0 }
                }
            case .locating, .routing, .failed:
                SetupCard(setup: model.setup, onRetry: model.retry, onExit: model.exit)
            }

            if let message = style.state.errorMessage { MapErrorCard(message: message) }
        }
        .onAppear {
            style.load()
            model.begin()
            UIApplication.shared.isIdleTimerDisabled = true
        }
        .onDisappear {
            UIApplication.shared.isIdleTimerDisabled = false
            model.end()
        }
    }

    private func markers(_ state: NavigationState) -> [MapMarker] {
        let destinations = state.destinations
        return destinations.enumerated().map { index, waypoint in
            let last = index == destinations.count - 1
            return MapMarker(id: "destination-\(index)", location: waypoint.location, label: waypoint.label, active: last, variant: last ? .pin : .stop)
        }
    }
}

/// Before guidance starts: finding the user, finding the route, or why it could not.
private struct SetupCard: View {
    let setup: NavigationModel.Setup
    let onRetry: () -> Void
    let onExit: () -> Void

    var body: some View {
        VStack(spacing: 16) {
            switch setup {
            case .failed(let message):
                Text(message).multilineTextAlignment(.center)
                HStack(spacing: 12) {
                    Button("Close", action: onExit).buttonStyle(.bordered)
                    Button("Try again", action: onRetry).buttonStyle(.borderedProminent).tint(MapColors.navigationBanner)
                }
            default:
                ProgressView().controlSize(.large).tint(MapColors.navigationBanner)
                Text(setup == .routing ? "Finding the route…" : "Finding your location…").font(.headline)
                Button("Cancel", action: onExit).buttonStyle(.bordered)
            }
        }
        .padding(24)
        .background(Color(.systemBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .shadow(color: .black.opacity(0.2), radius: 8, y: 2)
        .padding(24)
    }
}

/// The navigation session behind ``RemaplyNavigationView``: the shared navigator, fed by Core
/// Location (or its own simulation), speaking through AVSpeechSynthesizer.
final class NavigationModel: ObservableObject {
    enum Plan {
        case destination(Waypoint, origin: LatLon?)
        case route(Route, waypoints: [Waypoint])
    }

    enum Setup: Equatable {
        case locating, routing, ready
        case failed(String)
    }

    @Published private(set) var state: NavigationState
    @Published private(set) var setup: Setup = .locating
    @Published var following = true

    private let plan: Plan
    private let profile: TravelProfile
    private let simulate: Bool
    private let onExit: () -> Void
    private let onArrive: (() -> Void)?
    private let navigator = Remaply.shared.createNavigator()
    private let location = DeviceLocation()
    private let speech = Speech()
    private var watcher: RemaplyCore.Cancellable?
    private var lastFix: LocationFix?
    private var started = false
    private var arrived = false

    init(plan: Plan, profile: TravelProfile, simulate: Bool, onExit: @escaping () -> Void, onArrive: (() -> Void)?) {
        self.plan = plan
        self.profile = profile
        self.simulate = simulate
        self.onExit = onExit
        self.onArrive = onArrive
        state = navigator.state.value as! NavigationState
        watcher = navigator.watch { [weak self] state in self?.update(state) }
        navigator.speechListener = { [weak self] text in self?.speech.say(text) }
        location.onFix = { [weak self] fix in self?.received(fix) }
        location.onAuthorizationChange = { [weak self] granted in self?.authorizationChanged(granted) }
    }

    deinit {
        watcher?.cancel()
        navigator.close()
    }

    func begin() {
        guard !started else { return }
        started = true
        switch plan {
        case let .route(route, waypoints):
            navigator.start(route: route, waypoints: waypoints, profile: profile, simulate: simulate)
            setup = .ready
            if !simulate { startLocation() }
        case let .destination(_, origin):
            if let origin, simulate {
                routeFrom(origin)
            } else {
                setup = .locating
                startLocation()
            }
        }
    }

    func end() {
        location.stop()
        speech.stop()
        navigator.stop()
    }

    func exit() {
        end()
        onExit()
    }

    func retry() {
        if let start = startPoint { routeFrom(start) } else { setup = .locating; startLocation() }
    }

    func setMuted(_ muted: Bool) {
        navigator.setMuted(muted: muted)
        if muted { speech.stop() }
    }

    private var startPoint: LatLon? {
        if case let .destination(_, origin) = plan, let origin { return origin }
        return lastFix?.location
    }

    private func update(_ state: NavigationState) {
        self.state = state
        if state.status == .arrived && !arrived {
            arrived = true
            following = true
            onArrive?()
        }
    }

    private func startLocation() {
        if location.isDenied {
            setup = .failed("Navigation needs your location. Allow location access in Settings.")
        } else if location.hasPermission {
            location.start()
        } else {
            location.requestPermission()
        }
    }

    private func authorizationChanged(_ granted: Bool) {
        if granted {
            location.start()
        } else if setup == .locating {
            setup = .failed("Navigation needs your location. Allow location access in Settings.")
        }
    }

    private func received(_ fix: LocationFix) {
        lastFix = fix
        if setup == .locating, case .destination = plan {
            routeFrom(fix.location)
        }
        if !simulate { navigator.onLocation(fix: fix) }
    }

    private func routeFrom(_ start: LatLon) {
        guard case let .destination(destination, _) = plan else { return }
        setup = .routing
        Task { @MainActor in
            do {
                let routes = try await Remaply.shared.directions.route(points: [start, destination.location], profile: profile, alternatives: 0)
                guard let route = routes.first else { throw NSError(domain: "Remaply", code: 0) }
                navigator.start(route: route, waypoints: [Waypoint(label: "Start", location: start), destination], profile: profile, simulate: simulate)
                if !simulate, let fix = lastFix { navigator.onLocation(fix: fix) }
                setup = .ready
            } catch {
                setup = .failed(RemaplySDK.message(for: error))
            }
        }
    }
}
