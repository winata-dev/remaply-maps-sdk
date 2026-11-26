package com.remaply.maps.search

import com.remaply.maps.geo.Geo
import com.remaply.maps.geo.LatLon
import com.remaply.maps.api.RemaplyApiException
import com.remaply.maps.api.RemaplyClient
import com.remaply.maps.api.apiKeyErrorMessage
import com.remaply.maps.util.Cancellable
import com.remaply.maps.util.toUserMessage
import com.remaply.maps.util.watchState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Copy of the GET /v1/search and /v1/reverse contracts (app/features/search/schemas.py in the API).
// Change both together when the contract changes.

@Serializable
data class Address(
    @SerialName("road_name") val roadName: String? = null,
    @SerialName("building_number") val buildingNumber: String? = null,
    val settlement: String? = null,
    val province: String? = null,
    @SerialName("country_code") val countryCode: String? = null,
    val country: String? = null,
)

@Serializable
data class Place(
    val id: String,
    val name: String,
    /** `poi`, `building`, `administrative_area`... A string so that new values do not break the app. */
    val type: String = "",
    val category: String = "",
    val categories: List<String> = emptyList(),
    val address: Address = Address(),
    @SerialName("virtual_address_code") val virtualAddressCode: String? = null,
    val location: LatLon,
    /** From the point the search was biased to; null when none was sent. */
    @SerialName("distance_m") val distanceM: Double? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    val phone: String? = null,
    val website: String? = null,
    val brand: String? = null,
) {
    /** `12 Victoria Parade, Suva, Fiji`. */
    val formattedAddress: String
        get() {
            val street = listOfNotNull(address.buildingNumber, address.roadName).filter { it.isNotBlank() }.joinToString(" ")
            // Many records have no settlement yet; province is the fallback.
            val area = address.settlement ?: address.province
            return listOfNotNull(street, area, address.country ?: address.countryCode).filter { it.isNotBlank() }.joinToString(", ")
        }

    /** `fast_food` → `Fast food`. */
    val formattedCategory: String
        get() = category.replace('_', ' ').replaceFirstChar { it.uppercase() }

    companion object {
        /** A point picked on the map, which is not a place in the search data. */
        fun droppedPin(location: LatLon): Place = Place(
            id = "pin:${location.lat},${location.lon}",
            name = com.remaply.maps.util.Format.coordinates(location.lat, location.lon),
            type = "pin",
            category = "dropped_pin",
            location = location,
        )
    }
}

@Serializable
internal data class SearchResponse(val results: List<Place>)

/** Categories for "search nearby": Overture category codes, which also match their children. */
data class NearbyCategory(val id: String, val label: String, val categories: List<String>)

object NearbyCategories {
    val all = listOf(
        NearbyCategory("restaurant", "Restaurants", listOf("restaurant")),
        NearbyCategory("cafe", "Cafes", listOf("cafe")),
        NearbyCategory("hotel", "Hotels", listOf("hotel")),
        NearbyCategory("atm", "ATMs", listOf("atm")),
        NearbyCategory("gas_station", "Gas stations", listOf("gas_station")),
        NearbyCategory("pharmacy", "Pharmacies", listOf("pharmacy")),
        NearbyCategory("hospital", "Health", listOf("hospital")),
    )

    /** Limits of /v1/reverse. */
    const val RADIUS_M = 5000
    const val LIMIT = 20
}

class RemaplySearch internal constructor(private val client: RemaplyClient) {
    /** Places matching [query], nearest to [near] first when given. The key needs the `search` scope. */
    @Throws(Exception::class)
    suspend fun search(query: String, near: LatLon?, limit: Int = 10): List<Place> =
        client.get(
            "/v1/search",
            mapOf("q" to query.trim(), "lat" to near?.lat, "lon" to near?.lon, "limit" to limit),
            SearchResponse.serializer(),
        ).results

    /** Places nearest to a point, nearest first. The key needs the `geocode` scope. */
    @Throws(Exception::class)
    suspend fun nearby(near: LatLon, categories: List<String>, radiusM: Int = NearbyCategories.RADIUS_M, limit: Int = NearbyCategories.LIMIT): List<Place> =
        client.get(
            "/v1/reverse",
            mapOf("lat" to near.lat, "lon" to near.lon, "category" to categories, "radius_m" to radiusM, "limit" to limit),
            SearchResponse.serializer(),
        ).results
}

data class SearchState(
    val text: String = "",
    /** The active nearby search; null when searching by text. */
    val nearby: NearbyCategory? = null,
    val results: List<Place> = emptyList(),
    val isFetching: Boolean = false,
    val errorMessage: String? = null,
    /** True once the map has moved far enough from where the nearby search was made. */
    val canSearchThisArea: Boolean = false,
) {
    val hasSearch: Boolean get() = nearby != null || text.isNotBlank()
}

/**
 * Search box state, as `useSearchBox` in the web app: debounced text search biased to the map
 * centre, or a nearby search for one category. Also used for the start and destination fields of
 * directions, with a smaller [limit].
 */
class SearchController(
    private val repository: RemaplySearch,
    private val limit: Int = 10,
    private val debounceMs: Long = 250,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()
    private var job: Job? = null
    private var mapCenter: LatLon? = null
    private var nearbyCenter: LatLon? = null

    /** The map centre: biases text searches and is where nearby searches look. */
    fun setMapCenter(center: LatLon?) {
        mapCenter = center
        val from = nearbyCenter
        val moved = from != null && center != null && Geo.distanceM(from, center) > SEARCH_AREA_MIN_MOVE_M
        if (moved != _state.value.canSearchThisArea) _state.value = _state.value.copy(canSearchThisArea = moved)
    }

    fun setText(text: String) {
        val current = _state.value
        // Text fields also report cursor moves with the same text: not a new search.
        if (text == current.text && current.nearby == null) return
        // The bias location is taken when the user types, not every time the map moves: otherwise
        // picking a result (the map flies there) would search again and reorder the results.
        val near = mapCenter
        nearbyCenter = null
        // Fetching from the first key press, so "no results" does not flash during the debounce.
        _state.value = current.copy(text = text, nearby = null, canSearchThisArea = false, errorMessage = null, isFetching = text.isNotBlank())
        job?.cancel()
        if (text.isBlank()) {
            _state.value = _state.value.copy(results = emptyList(), isFetching = false)
            return
        }
        job = scope.launch {
            delay(debounceMs)
            fetch { repository.search(text, near, limit) }
        }
    }

    /** Search one category around the map centre. Does nothing while there is no centre yet. */
    fun searchNearby(category: NearbyCategory) {
        val near = mapCenter ?: return
        searchNearbyAt(category, near)
    }

    /** Repeat the nearby search from the current map centre. */
    fun searchThisArea() {
        val category = _state.value.nearby ?: return
        searchNearby(category)
    }

    fun clear() {
        job?.cancel()
        nearbyCenter = null
        _state.value = SearchState()
    }

    fun watch(block: (SearchState) -> Unit): Cancellable = watchState(scope, state, block)

    fun close() = scope.cancel()

    private fun searchNearbyAt(category: NearbyCategory, near: LatLon) {
        nearbyCenter = near
        _state.value = _state.value.copy(text = category.label, nearby = category, canSearchThisArea = false, errorMessage = null)
        job?.cancel()
        job = scope.launch { fetch { repository.nearby(near, category.categories) } }
    }

    // Not named `run`: inside `launch {}` that would resolve to the stdlib `CoroutineScope.run {}`.
    private suspend fun fetch(request: suspend () -> List<Place>) {
        _state.value = _state.value.copy(isFetching = true)
        _state.value = try {
            _state.value.copy(results = request(), isFetching = false, errorMessage = null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value.copy(results = emptyList(), isFetching = false, errorMessage = searchErrorMessage(e))
        }
    }

    private companion object {
        /** How far the map must move before "Search this area" shows. */
        const val SEARCH_AREA_MIN_MOVE_M = 500.0
    }
}

fun searchErrorMessage(error: Throwable): String = when (error) {
    is RemaplyApiException -> when (error.code) {
        "scope_not_allowed" -> "The API key has no search scope. Add it in Remaply Console."
        "search_unavailable" -> "Search is unavailable right now. Try again shortly."
        else -> apiKeyErrorMessage(error) ?: "Search failed. Please try again."
    }
    else -> error.toUserMessage("Search failed. Please try again.")
}
