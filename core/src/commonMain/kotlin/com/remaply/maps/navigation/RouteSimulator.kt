package com.remaply.maps.navigation

import com.remaply.maps.directions.Route

/**
 * Drives along a route, for trying navigation on a simulator or at a desk. Each [next] moves
 * [intervalMs] further at the speed of the step being driven (its distance over its duration from
 * the API), so the drive takes about as long as the route says.
 */
class RouteSimulator(
    route: Route,
    private val intervalMs: Long = 1_000,
    /** Faster than real time, to try a long route quickly. */
    private val speedMultiplier: Double = 1.0,
) {
    private val path = RoutePath(route)
    private var along = 0.0
    private var timeMs = 0L

    val isFinished: Boolean get() = along >= path.length

    fun next(): LocationFix {
        val speed = speedAt(along) * speedMultiplier
        along = (along + speed * intervalMs / 1000.0).coerceAtMost(path.length)
        timeMs += intervalMs
        val point = path.pointAt(along)
        return LocationFix(
            lat = point.lat,
            lon = point.lon,
            accuracyM = 5.0,
            courseDeg = path.bearingAt(along),
            speedMps = speed,
            timestampMs = timeMs,
        )
    }

    /** The first fix, at the start of the route, standing still. */
    fun start(): LocationFix {
        val point = path.pointAt(0.0)
        return LocationFix(point.lat, point.lon, accuracyM = 5.0, courseDeg = path.bearingAt(0.0), speedMps = 0.0, timestampMs = 0)
    }

    private fun speedAt(along: Double): Double {
        val steps = path.steps
        if (steps.isEmpty()) return DEFAULT_SPEED_MPS
        val step = steps[path.stepIndexAt(along)]
        val speed = if (step.durationS > 0) step.distanceM / step.durationS else DEFAULT_SPEED_MPS
        return speed.coerceIn(MIN_SPEED_MPS, MAX_SPEED_MPS)
    }

    private companion object {
        const val DEFAULT_SPEED_MPS = 10.0
        const val MIN_SPEED_MPS = 1.2
        const val MAX_SPEED_MPS = 30.0
    }
}
