import Foundation
import MapLibre
import RemaplyCore

/// Routes MapLibre's requests through a delegate that adds the Remaply headers (API key, app
/// identity) to requests for the Remaply API host, and only those: tiles and sprites need the key,
/// the font server and other hosts must not get it.
///
/// MapLibre has one network configuration per process: an app that sets its own
/// `MLNNetworkConfiguration.sharedManager.delegate` replaces this one, and the map can no longer load
/// its tiles.
final class MapLibreSetup: NSObject, MLNNetworkConfigurationDelegate, @unchecked Sendable {
    private static let shared = MapLibreSetup()
    private static var installed = false

    /// Called on the main thread by the map views.
    static func ensure() {
        guard !installed else { return }
        installed = true
        MLNNetworkConfiguration.sharedManager.delegate = shared
    }

    // Called by MapLibre on background threads, for every request.
    func willSend(_ request: NSMutableURLRequest) -> NSMutableURLRequest {
        let core = Remaply.shared
        guard let host = core.mapRequestHost, request.url?.host?.lowercased() == host else { return request }
        for (name, value) in core.mapRequestHeaders {
            request.setValue(value, forHTTPHeaderField: name)
        }
        return request
    }
}
