package com.remaply.maps.navigation

import com.remaply.maps.directions.Route
import com.remaply.maps.directions.RouteStep
import com.remaply.maps.geo.Geo
import com.remaply.maps.geo.LatLon

/** Where a location falls on the route line. */
internal data class PathSnap(
    /** Index of the segment `points[segment]`-`points[segment + 1]`. */
    val segment: Int,
    /** Metres from the start of the route, along the line. */
    val along: Double,
    /** Metres from the location to the line. */
    val distanceM: Double,
)

/**
 * A route's line indexed for progress queries: distance along the line at every vertex, where each
 * step and each leg starts and ends. Distances along the line come from the geometry, not from the
 * API's `distance_m`, so positions and step boundaries agree with each other.
 */
internal class RoutePath(route: Route) {
    val points: List<LatLon> = route.points.ifEmpty { route.legs.flatMap { leg -> leg.steps.map { it.location } } }
    val steps: List<RouteStep> = route.legs.flatMap { it.steps }

    /** Distance along the line at each vertex. */
    val cumulative: DoubleArray = DoubleArray(points.size).also { cum ->
        for (i in 1 until points.size) cum[i] = cum[i - 1] + Geo.distanceM(points[i - 1], points[i])
    }
    val length: Double = cumulative.lastOrNull() ?: 0.0

    /** Distance along the line where each step starts. Steps start on a vertex of the line. */
    val stepStart: DoubleArray

    /** The leg each step belongs to. */
    val stepLeg: IntArray

    /** Distance along the line where each leg ends (at its waypoint). */
    val legEnd: DoubleArray

    init {
        stepStart = DoubleArray(steps.size)
        stepLeg = IntArray(steps.size)
        var vertex = 0
        var index = 0
        route.legs.forEachIndexed { legIndex, leg ->
            for (step in leg.steps) {
                // Search forward only: a route can pass the same point twice.
                vertex = nearestVertexFrom(step.location, vertex)
                stepStart[index] = cumulative.getOrElse(vertex) { 0.0 }
                stepLeg[index] = legIndex
                index++
            }
        }
        legEnd = DoubleArray(route.legs.size.coerceAtLeast(1)) { length }
        var stepIndex = 0
        route.legs.forEachIndexed { legIndex, leg ->
            val last = stepIndex + leg.steps.size - 1
            if (legIndex < route.legs.size - 1 && last >= stepIndex) {
                // The leg's `arrive` step starts at its waypoint.
                legEnd[legIndex] = stepStart[last] + if (steps[last].type == "arrive") 0.0 else steps[last].distanceM
            }
            stepIndex += leg.steps.size
        }
    }

    /** Index of the step being driven at [along]: the last one that starts at or before it. */
    fun stepIndexAt(along: Double): Int {
        var result = 0
        for (i in stepStart.indices) {
            if (stepStart[i] <= along + STEP_START_TOLERANCE_M) result = i else break
        }
        return result
    }

    fun legIndexAt(along: Double, arrivalM: Double): Int {
        for (i in legEnd.indices) if (along < legEnd[i] - arrivalM) return i
        return legEnd.lastIndex
    }

    /**
     * Snap [p] to the line. With [hint] (the segment of the previous fix), looks a short way back
     * and further ahead first, so a route that doubles back on the same road does not jump to the
     * other direction; falls back to the whole line when that window is far off.
     */
    fun snap(p: LatLon, hint: Int?, courseDeg: Double = -1.0): PathSnap {
        if (points.size < 2) {
            return PathSnap(0, 0.0, points.firstOrNull()?.let { Geo.distanceM(p, it) } ?: Double.MAX_VALUE)
        }
        val lastSegment = points.size - 2
        if (hint == null) return bestIn(p, 0, lastSegment, courseDeg)
        val from = (hint - 3).coerceAtLeast(0)
        var to = hint.coerceAtMost(lastSegment)
        while (to < lastSegment && (cumulative[to + 1] - cumulative[hint.coerceAtMost(lastSegment)] < WINDOW_AHEAD_M || to - hint < 5)) to++
        val local = bestIn(p, from, to, courseDeg)
        if (local.distanceM <= FAR_FROM_WINDOW_M) return local
        val global = bestIn(p, 0, lastSegment, courseDeg)
        return if (global.distanceM < local.distanceM - 20) global else local
    }

    /** The point [along] metres from the start. */
    fun pointAt(along: Double): LatLon {
        if (points.isEmpty()) return LatLon(0.0, 0.0)
        if (along <= 0 || points.size == 1) return points.first()
        if (along >= length) return points.last()
        val i = segmentAt(along)
        val segmentLength = cumulative[i + 1] - cumulative[i]
        val fraction = if (segmentLength > 0) (along - cumulative[i]) / segmentLength else 0.0
        return Geo.interpolate(points[i], points[i + 1], fraction)
    }

    /** Direction of the line at [along], degrees clockwise from north. */
    fun bearingAt(along: Double): Double {
        if (points.size < 2) return 0.0
        var i = segmentAt(along.coerceIn(0.0, length))
        // Skip zero-length segments (repeated points).
        while (i < points.size - 2 && cumulative[i + 1] - cumulative[i] < 0.5) i++
        return Geo.bearingDeg(points[i], points[i + 1])
    }

    /** The line from [along] to the end: what is left to drive. */
    fun remainingFrom(along: Double): List<LatLon> {
        if (points.size < 2) return points
        if (along <= 0) return points
        if (along >= length) return listOf(points.last())
        val i = segmentAt(along)
        return listOf(pointAt(along)) + points.subList(i + 1, points.size)
    }

    private fun segmentAt(along: Double): Int {
        // Binary search: the last vertex at or before `along`.
        var lo = 0
        var hi = points.size - 2
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (cumulative[mid] <= along) lo = mid else hi = mid - 1
        }
        return lo
    }

    private fun bestIn(p: LatLon, from: Int, to: Int, courseDeg: Double): PathSnap {
        var best: PathSnap? = null
        var bestScore = Double.MAX_VALUE
        for (i in from..to) {
            val projection = Geo.projectOnSegment(p, points[i], points[i + 1])
            val segmentLength = cumulative[i + 1] - cumulative[i]
            // Prefer the segment going the way the user moves, where two overlap.
            val against = courseDeg >= 0 && segmentLength > 1 &&
                Geo.angleDifferenceDeg(courseDeg, Geo.bearingDeg(points[i], points[i + 1])) > 100
            val score = projection.distanceM + if (against) WRONG_WAY_PENALTY_M else 0.0
            if (score < bestScore) {
                bestScore = score
                best = PathSnap(i, cumulative[i] + projection.fraction * segmentLength, projection.distanceM)
            }
        }
        return best!!
    }

    private fun nearestVertexFrom(location: LatLon, start: Int): Int {
        var best = start.coerceIn(0, (points.size - 1).coerceAtLeast(0))
        var bestDistance = Double.MAX_VALUE
        for (i in best until points.size) {
            val d = Geo.distanceM(location, points[i])
            if (d < bestDistance) {
                bestDistance = d
                best = i
                if (d < 1.0) break
            }
        }
        return best
    }

    private companion object {
        const val STEP_START_TOLERANCE_M = 3.0
        const val WINDOW_AHEAD_M = 400.0
        const val FAR_FROM_WINDOW_M = 50.0
        const val WRONG_WAY_PENALTY_M = 15.0
    }
}
