import RemaplyMaps
import SwiftUI

@main
struct SampleApp: App {
    var body: some Scene {
        WindowGroup { SampleScreen() }
    }
}

/// The Remaply Maps SDK in one screen: the map, place search, and navigation to the picked place.
/// Everything Remaply comes from the SDK; this file is only the screen around it.
struct SampleScreen: View {
    private struct Trip: Identifiable {
        let id = UUID()
        let destination: Waypoint
        let origin: CLLocationCoordinate2D?
        let simulate: Bool
    }

    @State private var query = ""
    @State private var results: [Place] = []
    @State private var selected: Place?
    @State private var focus: MapFocus?
    @State private var center: CLLocationCoordinate2D?
    @State private var errorMessage: String?
    @State private var trip: Trip?
    @State private var searchTask: Task<Void, Never>?

    var body: some View {
        ZStack {
            RemaplyMapView(
                markers: (selected.map { [$0] } ?? results).map {
                    MapMarker(id: $0.id, coordinate: $0.location.coordinate, title: $0.name, active: $0.id == selected?.id)
                },
                showsUserLocation: true,
                focus: focus,
                onMarkerTap: { id in
                    if let place = results.first(where: { $0.id == id }) { select(place) }
                },
                onCameraIdle: { camera in center = camera.center.coordinate }
            )
            .ignoresSafeArea()

            VStack(spacing: 8) {
                TextField("Search places", text: $query)
                    .textFieldStyle(.plain)
                    .padding(14)
                    .background(.background, in: RoundedRectangle(cornerRadius: 14))
                    .shadow(color: .black.opacity(0.15), radius: 6, y: 2)
                    .onChange(of: query) { search($0) }
                if selected == nil && !results.isEmpty {
                    List(results, id: \.id) { place in
                        Button { select(place) } label: {
                            VStack(alignment: .leading) {
                                Text(place.name).font(.headline)
                                Text(place.formattedAddress).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                    .listStyle(.plain)
                    .frame(maxHeight: 280)
                    .clipShape(RoundedRectangle(cornerRadius: 14))
                }
                if let errorMessage { Text(errorMessage).foregroundStyle(.red) }
                Spacer()
                if let place = selected { card(for: place) }
            }
            .padding(12)
        }
        .onAppear { RemaplySDK.requestLocationPermission() }
        .fullScreenCover(item: $trip) { trip in
            RemaplyNavigationView(
                destination: trip.destination,
                origin: trip.origin,
                simulate: trip.simulate,
                onExit: { self.trip = nil }
            )
        }
    }

    private func card(for place: Place) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(place.name).font(.title2.bold())
            Text(place.formattedAddress).foregroundStyle(.secondary)
            HStack {
                let destination = Waypoint(name: place.name, coordinate: place.location.coordinate)
                Button("Navigate") { trip = Trip(destination: destination, origin: nil, simulate: false) }
                    .buttonStyle(.borderedProminent)
                // A simulated drive from the user's position (no origin): drives itself, no GPS needed after the start.
                Button("Simulate") { trip = Trip(destination: destination, origin: nil, simulate: true) }
                    .buttonStyle(.bordered)
                Button("Close") { selected = nil }.buttonStyle(.bordered)
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.background, in: RoundedRectangle(cornerRadius: 20))
        .shadow(color: .black.opacity(0.15), radius: 8, y: 2)
    }

    private func select(_ place: Place) {
        selected = place
        focus = MapFocus.Point(location: place.location, zoom: nil)
    }

    /// Search as the user types, a moment after they stop.
    private func search(_ text: String) {
        selected = nil
        searchTask?.cancel()
        guard !text.trimmingCharacters(in: .whitespaces).isEmpty else { results = []; return }
        searchTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 300_000_000)
            guard !Task.isCancelled else { return }
            do {
                results = try await RemaplySDK.search(text, near: center, limit: 8)
                errorMessage = nil
            } catch {
                errorMessage = RemaplySDK.message(for: error)
            }
        }
    }
}
