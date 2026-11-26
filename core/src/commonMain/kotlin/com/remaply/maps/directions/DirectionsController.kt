package com.remaply.maps.directions

import com.remaply.maps.geo.LatLon
import com.remaply.maps.util.Cancellable
import com.remaply.maps.util.Format
import com.remaply.maps.util.watchState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DirectionsState(
    /** The start, then the destinations in order. Always at least two; null while not chosen. */
    val waypoints: List<Waypoint?> = listOf(null, null),
    val profile: TravelProfile = TravelProfile.CAR,
    /** The best route first, then alternatives. Empty until every point is chosen. */
    val routes: List<Route> = emptyList(),
    /** Index in [routes] of the route shown in front, with its steps. */
    val activeIndex: Int = 0,
    /** The point a map tap fills in: the field used last, else the first empty one. */
    val pickTarget: Int? = null,
    val isFetching: Boolean = false,
    val errorMessage: String? = null,
) {
    val isComplete: Boolean get() = waypoints.none { it == null }

    /** False once the API maximum of points is reached. */
    val canAddDestination: Boolean get() = waypoints.size < RemaplyDirections.MAX_POINTS

    val activeRoute: Route? get() = routes.getOrNull(activeIndex)

    /** The index a map tap would fill in, or null when every point is chosen. */
    val mapPickIndex: Int? get() = pickTarget ?: waypoints.indexOf(null).takeIf { it >= 0 }

    /** The chosen points, when complete. */
    val chosenWaypoints: List<Waypoint> get() = waypoints.filterNotNull()

    // For Swift, where a list with nulls arrives with NSNull in their place.
    val waypointCount: Int get() = waypoints.size

    fun waypointAt(index: Int): Waypoint? = waypoints.getOrNull(index)
}

/**
 * State of the directions panel, as `useDirections` in the web app: the trip (start, stops,
 * destination), the way of travelling and the routes for them, fetched whenever the trip is
 * complete and changes. Kept outside the map so the screen decides what to draw.
 */
class DirectionsController(private val repository: RemaplyDirections) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(DirectionsState())
    val state: StateFlow<DirectionsState> = _state.asStateFlow()
    private var job: Job? = null

    /** Recent answers, so switching back to a profile shows its routes at once (as the web's query cache). */
    private val cache = LinkedHashMap<String, List<Route>>()

    fun setWaypoint(index: Int, waypoint: Waypoint?) {
        val current = _state.value
        if (index !in current.waypoints.indices) return
        val next = current.waypoints.mapIndexed { i, w -> if (i == index) waypoint else w }
        // Once filled in, a map tap goes to the next empty point, not here again.
        val target = if (waypoint != null && index == current.pickTarget) null else current.pickTarget
        changeTrip(next, pickTarget = target)
    }

    fun addDestination() {
        val current = _state.value
        if (!current.canAddDestination) return
        changeTrip(current.waypoints + null, pickTarget = current.waypoints.size)
    }

    /** Remove a point. With only two left, the point is cleared instead. */
    fun removeWaypoint(index: Int) {
        val current = _state.value
        if (index !in current.waypoints.indices) return
        val next = if (current.waypoints.size <= 2) {
            current.waypoints.mapIndexed { i, w -> if (i == index) null else w }
        } else {
            current.waypoints.filterIndexed { i, _ -> i != index }
        }
        changeTrip(next, pickTarget = null)
    }

    /** Reverse the trip: the start becomes the last destination. */
    fun swap() = changeTrip(_state.value.waypoints.reversed(), pickTarget = _state.value.pickTarget)

    fun setPickTarget(index: Int?) {
        _state.value = _state.value.copy(pickTarget = index)
    }

    /** A map tap: fill in the pick target with that location, labelled with its coordinates. */
    fun pickOnMap(location: LatLon) {
        val index = _state.value.mapPickIndex ?: return
        setWaypoint(index, Waypoint(Format.coordinates(location.lat, location.lon), location))
        setPickTarget(null)
    }

    /** Start a new trip, empty or to [destination], with the start field up first. */
    fun reset(destination: Waypoint? = null) = changeTrip(listOf(null, destination), pickTarget = 0)

    fun setProfile(profile: TravelProfile) {
        if (profile == _state.value.profile) return
        _state.value = _state.value.copy(profile = profile, activeIndex = 0)
        refresh()
    }

    fun setActiveIndex(index: Int) {
        if (index in _state.value.routes.indices) _state.value = _state.value.copy(activeIndex = index)
    }

    /** Ask again, for example after an error. */
    fun retry() {
        cache.remove(cacheKey(_state.value))
        refresh()
    }

    fun watch(block: (DirectionsState) -> Unit): Cancellable = watchState(scope, state, block)

    fun close() = scope.cancel()

    private fun changeTrip(waypoints: List<Waypoint?>, pickTarget: Int?) {
        // A new trip shows its best route first.
        _state.value = _state.value.copy(waypoints = waypoints, pickTarget = pickTarget, activeIndex = 0)
        refresh()
    }

    private fun refresh() {
        job?.cancel()
        val current = _state.value
        if (!current.isComplete) {
            _state.value = current.copy(routes = emptyList(), isFetching = false, errorMessage = null)
            return
        }
        val key = cacheKey(current)
        cache[key]?.let {
            _state.value = current.copy(routes = it, isFetching = false, errorMessage = null)
            return
        }
        // The old routes stay on the map while the new ones load, instead of flashing an empty map.
        _state.value = current.copy(isFetching = true, errorMessage = null)
        val points = current.chosenWaypoints.map { it.location }
        job = scope.launch {
            try {
                val routes = repository.route(points, current.profile, RemaplyDirections.MAX_ALTERNATIVES)
                remember(key, routes)
                _state.value = _state.value.copy(routes = routes, isFetching = false, errorMessage = null, activeIndex = 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(routes = emptyList(), isFetching = false, errorMessage = directionsErrorMessage(e))
            }
        }
    }

    private fun remember(key: String, routes: List<Route>) {
        cache.remove(key)
        cache[key] = routes
        while (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
    }

    private fun cacheKey(state: DirectionsState): String =
        state.profile.wire + "|" + state.chosenWaypoints.joinToString(";") { "${it.location.lat},${it.location.lon}" }

    private companion object {
        const val CACHE_SIZE = 20
    }
}
