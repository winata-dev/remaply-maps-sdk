package com.remaply.maps

import com.remaply.maps.api.RemaplyClient
import com.remaply.maps.api.createHttpClient
import com.remaply.maps.directions.DirectionsController
import com.remaply.maps.directions.RemaplyDirections
import com.remaply.maps.map.MapStyleController
import com.remaply.maps.map.MapStyleLoader
import com.remaply.maps.navigation.RemaplyNavigator
import com.remaply.maps.search.RemaplySearch
import com.remaply.maps.search.SearchController

/**
 * Entry point of the Remaply Maps SDK.
 *
 * The SDK finds your API key by itself: on Android from `REMAPLY_API_KEY` in your app's manifest
 * placeholders, on iOS from `REMAPLY_API_KEY` in Info.plist or the environment. Call [configure] only
 * to set the key in code instead.
 *
 * ```kotlin
 * val places = Remaply.search.search("hospital", near = LatLon(-18.1416, 178.4419))
 * val routes = Remaply.directions.route(listOf(start, end), TravelProfile.CAR)
 * ```
 *
 * Swift: `Remaply.shared.search`, or the Swift helpers of the RemaplyMaps package.
 */
object Remaply {
    /** The Remaply Platform API. */
    const val DEFAULT_API_BASE_URL: String = "https://api.remaply.com"

    /** The SDK version, e.g. `0.1.0`. */
    val version: String get() = RemaplyBuild.VERSION

    /** Use [apiKey] (a publishable `rmp_pk_...` key) instead of the one from the app's configuration. */
    fun configure(apiKey: String) = configure(apiKey, DEFAULT_API_BASE_URL)

    /** Use [apiKey] with another Remaply API, such as a staging environment. */
    fun configure(apiKey: String, apiBaseUrl: String) {
        RemaplyConfig.explicitApiKey = apiKey.trim()
        RemaplyConfig.remaplyApiBaseUrl = apiBaseUrl.trim().trimEnd('/')
    }

    /** True when an API key was found or set. Without one, every request fails with `missing_api_key`. */
    val isConfigured: Boolean get() = RemaplyConfig.isRemaplyConfigured

    /**
     * A MapLibre style file to show instead of Remaply's default style. It needs a vector source
     * named `remaply`; the SDK points it at the Remaply tiles. Empty: the default style.
     */
    var mapStyleUrl: String
        get() = RemaplyConfig.mapStyleUrl
        set(value) {
            RemaplyConfig.mapStyleUrl = value.trim()
        }

    /** Places and addresses: text search and nearby search. */
    val search: RemaplySearch by lazy { RemaplySearch(client) }

    /** Routes between places, with turn-by-turn steps. */
    val directions: RemaplyDirections by lazy { RemaplyDirections(client) }

    /** Loads the map style for map views. */
    val mapStyle: MapStyleLoader by lazy { MapStyleLoader(client) }

    /** A new turn-by-turn navigation session. Call `close()` on it when done. */
    fun createNavigator(): RemaplyNavigator = RemaplyNavigator(directions, search)

    /** A search box's state: debounced search as the user types. Call `close()` on it when done. */
    fun createSearchController(limit: Int): SearchController = SearchController(search, limit)

    /** A directions panel's state: start, stops, destination and their routes. Call `close()` on it when done. */
    fun createDirectionsController(): DirectionsController = DirectionsController(directions)

    /** Loads the map style once, for a map view. Call `close()` on it when done. */
    fun createMapStyleController(): MapStyleController = MapStyleController(mapStyle)

    /**
     * Host of the Remaply API. Map views add [mapRequestHeaders] to MapLibre's own requests (tiles,
     * sprites) for this host only.
     */
    val mapRequestHost: String? get() = client.host

    /** The API key and app identity headers, for MapLibre's requests to [mapRequestHost]. */
    val mapRequestHeaders: Map<String, String> get() = client.requestHeaders

    internal val client: RemaplyClient by lazy { RemaplyClient(createHttpClient()) }
}

/** Settings read by the SDK's internals. */
internal object RemaplyConfig {
    var explicitApiKey: String? = null
    var remaplyApiBaseUrl: String = Remaply.DEFAULT_API_BASE_URL
    var mapTileset: String = "remaply"
    var mapStyleUrl: String = ""

    /** The key set in code, else the one from the app's configuration (see [PlatformEnvironment]). */
    val remaplyApiKey: String
        get() = explicitApiKey?.takeIf { it.isNotEmpty() } ?: PlatformEnvironment.apiKey()?.trim().orEmpty()

    /** For keys restricted to apps: `X-Android-Package` and `X-Android-Cert`, or `X-Ios-Bundle-Identifier`. */
    val appIdentityHeaders: Map<String, String>
        get() = PlatformEnvironment.identityHeaders() + ("X-Remaply-Sdk" to "${PlatformEnvironment.platformName}/${RemaplyBuild.VERSION}")

    val isRemaplyConfigured: Boolean get() = remaplyApiKey.isNotEmpty()
}

/** What only the platform knows: where the app keeps its API key, and who the app is. */
internal expect object PlatformEnvironment {
    val platformName: String

    /** The API key from the app's configuration, or null. */
    fun apiKey(): String?

    fun identityHeaders(): Map<String, String>
}
