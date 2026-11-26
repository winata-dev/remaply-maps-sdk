package com.remaply.maps.navigation

import com.remaply.maps.directions.RemaplyDirections
import com.remaply.maps.directions.Route
import com.remaply.maps.directions.RouteStep
import com.remaply.maps.directions.TravelProfile
import com.remaply.maps.directions.Waypoint
import com.remaply.maps.directions.directionsErrorMessage
import com.remaply.maps.geo.LatLon
import com.remaply.maps.map.MapPuck
import com.remaply.maps.search.Place
import com.remaply.maps.search.RemaplySearch
import com.remaply.maps.search.searchErrorMessage
import com.remaply.maps.util.Cancellable
import com.remaply.maps.util.watchState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class NavigationStatus {
    IDLE,

    /** Following the route. */
    NAVIGATING,

    /** Asking for a new route: off the route, or a stop was added. */
    REROUTING,

    /** At the last destination. */
    ARRIVED,
}

data class NavigationState(
    val status: NavigationStatus = NavigationStatus.IDLE,
    val route: Route? = null,
    val profile: TravelProfile = TravelProfile.CAR,
    /** The stops and destination still ahead, in order. */
    val destinations: List<Waypoint> = emptyList(),
    /** The step being driven. */
    val currentStep: RouteStep? = null,
    /** The next maneuver: what the banner shows. */
    val nextStep: RouteStep? = null,
    /** The maneuver after [nextStep] ("Then slight left in 1.4 km"). */
    val thenStep: RouteStep? = null,
    /** From [nextStep] to [thenStep]. */
    val thenDistanceM: Double = 0.0,
    /** From [nextStep] to the end, for the list of turns in the sheet. */
    val upcomingSteps: List<RouteStep> = emptyList(),
    val distanceToNextStepM: Double = 0.0,
    val distanceRemainingM: Double = 0.0,
    val durationRemainingS: Double = 0.0,
    /** Speed from the last fix in km/h; negative when unknown. */
    val speedKmh: Double = -1.0,
    /** Where to draw the user. Null until the first fix. */
    val puck: MapPuck? = null,
    /** The route still to drive, from the user's position. */
    val remainingLine: List<LatLon> = emptyList(),
    val isOffRoute: Boolean = false,
    val isSimulating: Boolean = false,
    val isMuted: Boolean = false,
    /** Waiting for the first location fix. */
    val isWaitingForLocation: Boolean = false,
    /** A stop reached on the way, until the user drives on: "Arrived at Suva Market". */
    val reachedStop: Waypoint? = null,
    /** Fuel or parking offered from the sheet's chips. */
    val alongRoute: AlongRouteState = AlongRouteState(),
    /** Copy to show, for example when a new route could not be found. */
    val errorMessage: String? = null,
) {
    val isActive: Boolean get() = status != NavigationStatus.IDLE

    /**
     * The banner's title: the road of the next maneuver ("Victoria Parade"), the stop or destination
     * when the next maneuver is arriving, else its instruction (a roundabout has no road name).
     */
    val bannerTitle: String
        get() {
            val next = nextStep ?: return currentStep?.instruction.orEmpty()
            if (next.type == "arrive") return destinations.firstOrNull()?.label ?: next.instruction
            return next.roadNames.firstOrNull() ?: next.instruction
        }
}

/**
 * A turn-by-turn navigation session, shared by Android and iOS: feed it location fixes with
 * [onLocation] (or let it [simulate][start] a drive) and observe [state]. It follows the route,
 * asks for a new one when the user leaves it, says the instructions through [speechListener], and
 * finds fuel along the way or parking at the destination.
 *
 * Routes come from `GET /v1/route` with steps, the same request the directions panel makes, so the
 * route the user picked is the one they navigate.
 */
class RemaplyNavigator(
    private val repository: RemaplyDirections,
    private val search: RemaplySearch,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(NavigationState())
    val state: StateFlow<NavigationState> = _state.asStateFlow()

    /** Called on the main thread with each sentence to say. Not called while muted. */
    var speechListener: ((String) -> Unit)? = null

    private var tracker: RouteTracker? = null
    private var prompts: VoicePrompts? = null
    private var simulation: Job? = null
    private var reroute: Job? = null
    private var alongRouteJob: Job? = null
    private var lastRerouteAtMs = Long.MIN_VALUE / 2
    private var lastFix: LocationFix? = null
    private var lastAlong = 0.0
    private var stopsReachedOnRoute = 0
    private var announcedDeparture = false

    /**
     * Start navigating [route] through [waypoints] (the start, then the destinations, as picked in
     * the directions panel). With [simulate], the session drives the route itself and ignores
     * [onLocation].
     */
    fun start(route: Route, waypoints: List<Waypoint>, profile: TravelProfile, simulate: Boolean) {
        stopInternal()
        _state.value = NavigationState(
            status = NavigationStatus.NAVIGATING,
            profile = profile,
            destinations = waypoints.drop(1),
            isSimulating = simulate,
            isMuted = _state.value.isMuted,
            isWaitingForLocation = !simulate,
        )
        useRoute(route)
        if (simulate) startSimulation(route)
    }

    /** A position from the device. Ignored while simulating or not navigating. */
    fun onLocation(fix: LocationFix) {
        if (_state.value.isSimulating) return
        handle(fix)
    }

    fun setMuted(muted: Boolean) {
        _state.value = _state.value.copy(isMuted = muted)
    }

    fun stop() {
        stopInternal()
        _state.value = NavigationState(isMuted = _state.value.isMuted)
    }

    /** Look for fuel along the road ahead, or parking around the destination. */
    fun showAlongRoute(kind: AlongRouteKind) {
        val tracker = tracker ?: return
        val destination = _state.value.destinations.lastOrNull()?.location ?: tracker.path.points.lastOrNull() ?: return
        val from = lastAlong
        alongRouteJob?.cancel()
        _state.value = _state.value.copy(alongRoute = AlongRouteState(kind, isLoading = true))
        alongRouteJob = scope.launch {
            val result = try {
                val places = when (kind) {
                    AlongRouteKind.FUEL -> fuelAhead(tracker, from)
                    AlongRouteKind.PARKING -> AlongRoute.near(
                        destination,
                        search.nearby(destination, listOf("parking"), radiusM = AlongRoute.PARKING_RADIUS_M, limit = 10),
                    )
                }
                val empty = when (kind) {
                    AlongRouteKind.FUEL -> "No fuel stations along the road ahead."
                    AlongRouteKind.PARKING -> "No parking found near the destination."
                }
                AlongRouteState(kind, places, errorMessage = if (places.isEmpty()) empty else null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AlongRouteState(kind, errorMessage = searchErrorMessage(e))
            }
            if (_state.value.alongRoute.kind == kind) _state.value = _state.value.copy(alongRoute = result)
        }
    }

    fun clearAlongRoute() {
        alongRouteJob?.cancel()
        _state.value = _state.value.copy(alongRoute = AlongRouteState())
    }

    /** Stop at [place] first (a fuel station), then carry on to the same destinations. */
    fun addStop(place: Place) {
        val destinations = listOf(Waypoint(place.name, place.location)) + _state.value.destinations
        clearAlongRoute()
        requestRoute(destinations, skipDeparture = false)
    }

    /** End at [place] instead of the destination (a car park next to it). */
    fun replaceDestination(place: Place) {
        val destinations = _state.value.destinations.dropLast(1) + Waypoint(place.name, place.location)
        clearAlongRoute()
        requestRoute(destinations, skipDeparture = false)
    }

    fun watch(block: (NavigationState) -> Unit): Cancellable = watchState(scope, state, block)

    fun close() = scope.cancel()

    private fun stopInternal() {
        simulation?.cancel()
        reroute?.cancel()
        alongRouteJob?.cancel()
        tracker = null
        prompts = null
        lastFix = null
        lastAlong = 0.0
        stopsReachedOnRoute = 0
        announcedDeparture = false
        lastRerouteAtMs = Long.MIN_VALUE / 2
    }

    private fun useRoute(route: Route) {
        val profile = _state.value.profile
        tracker = RouteTracker(route, profile)
        prompts = VoicePrompts(profile)
        stopsReachedOnRoute = 0
        announcedDeparture = false
        lastAlong = 0.0
        _state.value = _state.value.copy(route = route, remainingLine = route.points, distanceRemainingM = route.distanceM, durationRemainingS = route.durationS)
    }

    private fun startSimulation(route: Route) {
        simulation?.cancel()
        simulation = scope.launch {
            val simulator = RouteSimulator(route)
            handle(simulator.start())
            while (isActive && !simulator.isFinished && _state.value.status != NavigationStatus.ARRIVED) {
                delay(SIMULATION_INTERVAL_MS)
                handle(simulator.next())
            }
        }
    }

    private fun handle(fix: LocationFix) {
        val current = _state.value
        if (!current.isActive || current.status == NavigationStatus.ARRIVED) return
        val tracker = tracker ?: return
        lastFix = fix
        val progress = tracker.update(fix)
        lastAlong = progress.along
        val steps = tracker.steps

        if (!announcedDeparture) {
            announcedDeparture = true
            prompts?.departure(steps, progress.distanceToNextStepM)?.let(::say)
        }

        // Stops reached on the way: say so once, and drop them from what is ahead.
        var destinations = current.destinations
        var reachedStop = current.reachedStop
        while (progress.legIndex > stopsReachedOnRoute && destinations.size > 1) {
            val stop = destinations.first()
            val leg = stopsReachedOnRoute
            val arriveStep = steps.indices.firstOrNull { tracker.path.stepLeg[it] == leg && steps[it].type == "arrive" }
            say(arriveStep?.let { steps[it].instruction } ?: "You have arrived at ${stop.label}.")
            reachedStop = stop
            destinations = destinations.drop(1)
            stopsReachedOnRoute++
        }

        val nextIndex = progress.stepIndex + 1
        val next = steps.getOrNull(nextIndex)
        val then = if (next != null) steps.getOrNull(nextIndex + 1) else null
        // The "arrived at stop" card stays until the user has driven on 50 m.
        if (reachedStop != null && progress.distanceToNextStepM < stepLength(tracker, progress.stepIndex) - 50) reachedStop = null
        val speedKmh = if (fix.speedMps >= 0) fix.speedMps * 3.6 else -1.0

        if (progress.hasArrived) {
            simulation?.cancel()
            say(steps.lastOrNull { it.type == "arrive" }?.instruction ?: "You have arrived at your destination.")
            _state.value = current.copy(
                status = NavigationStatus.ARRIVED,
                destinations = destinations.takeLast(1),
                puck = MapPuck(progress.position, progress.bearing, fix.accuracyM),
                remainingLine = emptyList(),
                distanceRemainingM = 0.0,
                durationRemainingS = 0.0,
                distanceToNextStepM = 0.0,
                currentStep = steps.lastOrNull(),
                nextStep = null,
                thenStep = null,
                upcomingSteps = emptyList(),
                speedKmh = speedKmh,
                isOffRoute = false,
                isWaitingForLocation = false,
                reachedStop = null,
                alongRoute = AlongRouteState(),
            )
            return
        }

        prompts?.promptFor(progress, steps, { stepLength(tracker, it) }, fix.speedMps)?.let(::say)

        _state.value = current.copy(
            destinations = destinations,
            currentStep = steps.getOrNull(progress.stepIndex),
            nextStep = next,
            thenStep = then,
            thenDistanceM = if (then != null) stepLength(tracker, nextIndex) else 0.0,
            upcomingSteps = if (nextIndex < steps.size) steps.subList(nextIndex, steps.size) else emptyList(),
            distanceToNextStepM = progress.distanceToNextStepM,
            distanceRemainingM = progress.distanceRemainingM,
            durationRemainingS = progress.durationRemainingS,
            speedKmh = speedKmh,
            puck = MapPuck(progress.position, progress.bearing, fix.accuracyM),
            remainingLine = tracker.remainingLine(progress.along),
            isOffRoute = progress.isOffRoute,
            isWaitingForLocation = false,
            reachedStop = reachedStop,
        )

        if (progress.isOffRoute) maybeReroute(fix)
    }

    private fun maybeReroute(fix: LocationFix) {
        if (reroute?.isActive == true) return
        if (fix.timestampMs - lastRerouteAtMs < MIN_REROUTE_INTERVAL_MS) return
        lastRerouteAtMs = fix.timestampMs
        // The user is already moving: skip the depart instruction of the new route.
        requestRoute(_state.value.destinations, skipDeparture = true)
    }

    /**
     * A new route from where the user is through [destinations]. On failure the old route stays,
     * with a message; while off the route, the next fixes try again after [MIN_REROUTE_INTERVAL_MS].
     */
    private fun requestRoute(destinations: List<Waypoint>, skipDeparture: Boolean) {
        val from = lastFix?.location ?: _state.value.puck?.location ?: return
        if (destinations.isEmpty()) return
        reroute?.cancel()
        _state.value = _state.value.copy(status = NavigationStatus.REROUTING)
        reroute = scope.launch {
            try {
                val points = listOf(from) + destinations.map { it.location }
                val route = repository.route(points, _state.value.profile, alternatives = 0).first()
                if (_state.value.status != NavigationStatus.REROUTING) return@launch
                _state.value = _state.value.copy(
                    status = NavigationStatus.NAVIGATING,
                    destinations = destinations,
                    errorMessage = null,
                    isOffRoute = false,
                )
                useRoute(route)
                announcedDeparture = skipDeparture
                // A simulated drive carries on along the new route, which starts where the user is.
                if (_state.value.isSimulating) startSimulation(route) else lastFix?.let(::handle)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.status == NavigationStatus.REROUTING) {
                    _state.value = _state.value.copy(status = NavigationStatus.NAVIGATING, errorMessage = directionsErrorMessage(e))
                }
            }
        }
    }

    /** Fuel stations near the road from [from] to [AlongRoute.LOOKAHEAD_M] ahead. */
    private suspend fun fuelAhead(tracker: RouteTracker, from: Double): List<RoutePlace> = coroutineScope {
        val path = tracker.path
        val samples = AlongRoute.samplePoints(path, from, minOf(path.length, from + AlongRoute.LOOKAHEAD_M))
        val found = samples.map { point ->
            async { search.nearby(point, listOf("gas_station"), radiusM = AlongRoute.SAMPLE_RADIUS_M, limit = 20) }
        }.awaitAll().flatten()
        AlongRoute.ahead(path, found, from).take(MAX_PLACES)
    }

    private fun stepLength(tracker: RouteTracker, index: Int): Double {
        val starts = tracker.path.stepStart
        if (index !in starts.indices) return 0.0
        val end = starts.getOrNull(index + 1) ?: tracker.path.length
        return end - starts[index]
    }

    private fun say(text: String) {
        if (!_state.value.isMuted) speechListener?.invoke(text)
    }

    private companion object {
        const val SIMULATION_INTERVAL_MS = 1_000L
        const val MIN_REROUTE_INTERVAL_MS = 8_000L
        const val MAX_PLACES = 10
    }
}
