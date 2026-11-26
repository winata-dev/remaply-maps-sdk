package com.remaply.maps.navigation

import com.remaply.maps.directions.Route
import com.remaply.maps.directions.RouteStep
import com.remaply.maps.directions.TravelProfile
import com.remaply.maps.geo.Geo
import com.remaply.maps.geo.LatLon

/**
 * A position from the device (or the simulator). Unknown values are negative, as in CoreLocation,
 * so Swift can pass plain numbers.
 */
data class LocationFix(
    val lat: Double,
    val lon: Double,
    /** Horizontal accuracy radius in metres; negative when unknown. */
    val accuracyM: Double = -1.0,
    /** Direction of travel, degrees clockwise from north; negative when unknown. */
    val courseDeg: Double = -1.0,
    /** Metres per second; negative when unknown. */
    val speedMps: Double = -1.0,
    val timestampMs: Long = 0,
) {
    val location: LatLon get() = LatLon(lat, lon)
}

/** Progress along a route after one [LocationFix]. */
data class RouteProgress(
    /** The fix moved onto the route line, or the fix itself while off the route. */
    val position: LatLon,
    /** Direction to draw the puck and point the camera: the route's, or the device's while off it. */
    val bearing: Double,
    /** Metres travelled along the route. */
    val along: Double,
    val distanceFromRouteM: Double,
    /** Index of the step being driven, in all the route's steps (legs one after the other). */
    val stepIndex: Int,
    val legIndex: Int,
    /** Metres to the start of the next step (the next maneuver). */
    val distanceToNextStepM: Double,
    val distanceRemainingM: Double,
    val durationRemainingS: Double,
    /** Off the route for long enough that a new route is needed. */
    val isOffRoute: Boolean,
    /** Within arrival distance of the last destination. */
    val hasArrived: Boolean,
)

/**
 * Follows a [Route] from location fixes: snaps each fix to the route line, works out the current
 * step, leg and what is left, and decides when the user has left the route or arrived. Pure logic,
 * no timers or I/O, so it is tested with plain fixes (see RouteTrackerTest).
 */
class RouteTracker(val route: Route, private val profile: TravelProfile) {
    internal val path = RoutePath(route)
    private var segment: Int? = null
    private var lastAlong = 0.0
    private var offRouteFixes = 0
    private var offRouteSinceMs = 0L

    val steps: List<RouteStep> get() = path.steps

    fun update(fix: LocationFix): RouteProgress {
        val snap = path.snap(fix.location, segment, if (fix.speedMps > MIN_SPEED_FOR_COURSE) fix.courseDeg else -1.0)
        val threshold = offRouteThreshold(fix.accuracyM)
        val onRoute = snap.distanceM <= threshold
        // Very rough fixes say little about where the user is: do not count them either way.
        val trustworthy = fix.accuracyM < 0 || fix.accuracyM <= MAX_TRUSTED_ACCURACY_M
        if (onRoute) {
            offRouteFixes = 0
        } else if (trustworthy) {
            if (offRouteFixes == 0) offRouteSinceMs = fix.timestampMs
            offRouteFixes++
        }
        val offRoute = offRouteFixes >= OFF_ROUTE_FIXES && fix.timestampMs - offRouteSinceMs >= OFF_ROUTE_MIN_MS

        var along = snap.along
        // GPS jitter can move a stationary user back a few metres; do not step back for that.
        if (along < lastAlong && lastAlong - along < JITTER_BACK_M) along = lastAlong
        if (onRoute) {
            segment = snap.segment
            lastAlong = along
        }

        val stepIndex = path.stepIndexAt(along)
        val nextStart = path.stepStart.getOrNull(stepIndex + 1) ?: path.length
        val distanceToNext = (nextStart - along).coerceAtLeast(0.0)
        val remaining = (path.length - along).coerceAtLeast(0.0)
        val hasArrived = onRoute && remaining <= arrivalDistanceM ||
            Geo.distanceM(fix.location, path.points.lastOrNull() ?: fix.location) <= arrivalDistanceM && remaining < 2 * arrivalDistanceM

        val position = if (onRoute) path.pointAt(along) else fix.location
        val bearing = when {
            onRoute -> path.bearingAt(along)
            fix.courseDeg >= 0 -> fix.courseDeg
            else -> path.bearingAt(along)
        }
        return RouteProgress(
            position = position,
            bearing = bearing,
            along = along,
            distanceFromRouteM = snap.distanceM,
            stepIndex = stepIndex,
            legIndex = path.legIndexAt(along, arrivalDistanceM),
            distanceToNextStepM = distanceToNext,
            distanceRemainingM = remaining,
            durationRemainingS = durationRemaining(stepIndex, along),
            isOffRoute = offRoute && !hasArrived,
            hasArrived = hasArrived,
        )
    }

    /** The line still to drive from [along]. */
    fun remainingLine(along: Double): List<LatLon> = path.remainingFrom(along)

    /** Distance along the route where the leg [legIndex] ends. */
    fun legEnd(legIndex: Int): Double = path.legEnd.getOrElse(legIndex) { path.length }

    /** The current step's time scaled to what is left of it, plus every step after it. */
    private fun durationRemaining(stepIndex: Int, along: Double): Double {
        val steps = path.steps
        if (steps.isEmpty()) return route.durationS * (1 - along / path.length.coerceAtLeast(1.0))
        val start = path.stepStart[stepIndex]
        val end = path.stepStart.getOrNull(stepIndex + 1) ?: path.length
        val leftOfStep = if (end > start) ((end - along) / (end - start)).coerceIn(0.0, 1.0) else 0.0
        var total = steps[stepIndex].durationS * leftOfStep
        for (i in stepIndex + 1 until steps.size) total += steps[i].durationS
        return total
    }

    private val arrivalDistanceM: Double
        get() = if (profile == TravelProfile.FOOT) 10.0 else ARRIVAL_M

    private fun offRouteThreshold(accuracyM: Double): Double {
        val base = when (profile) {
            TravelProfile.FOOT, TravelProfile.BICYCLE -> 25.0
            else -> 40.0
        }
        return base + if (accuracyM > 0) accuracyM.coerceAtMost(40.0) else 10.0
    }

    private companion object {
        const val OFF_ROUTE_FIXES = 3
        const val OFF_ROUTE_MIN_MS = 2_000L
        const val MAX_TRUSTED_ACCURACY_M = 100.0
        const val JITTER_BACK_M = 20.0
        const val ARRIVAL_M = 25.0
        const val MIN_SPEED_FOR_COURSE = 2.0
    }
}
