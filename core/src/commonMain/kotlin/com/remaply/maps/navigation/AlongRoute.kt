package com.remaply.maps.navigation

import com.remaply.maps.geo.Geo
import com.remaply.maps.geo.LatLon
import com.remaply.maps.search.Place

/** Places to offer during navigation, from the sheet's chips. */
enum class AlongRouteKind {
    /** Fuel stations along the road ahead. */
    FUEL,

    /** Parking around the destination. */
    PARKING,
}

/** A place offered during navigation. */
data class RoutePlace(
    val place: Place,
    /** Ahead along the route (fuel), or from the destination (parking). */
    val distanceM: Double,
)

data class AlongRouteState(
    /** What is shown; null when nothing is. */
    val kind: AlongRouteKind? = null,
    val places: List<RoutePlace> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val isShown: Boolean get() = kind != null
}

/**
 * Finding places along a route with `/v1/reverse`, which searches around one point: search
 * around points spread along the road ahead, then keep the places close to the road, nearest
 * first. Pure geometry here; the requests are made by [RemaplyNavigator].
 */
internal object AlongRoute {
    /** How far ahead to look for fuel. */
    const val LOOKAHEAD_M = 15_000.0

    /** Radius of each search. With points [SAMPLE_STEP_M] apart, the circles overlap along the road. */
    const val SAMPLE_RADIUS_M = 1000

    const val SAMPLE_STEP_M = 1500.0

    /** At most this many searches per look. */
    const val MAX_SAMPLES = 10

    /** Places further than this from the road are not "on the route". */
    const val MAX_DETOUR_M = 300.0

    /** Around the destination, for parking. */
    const val PARKING_RADIUS_M = 1000

    /** Points from [from] to [to] metres along [path], about [SAMPLE_STEP_M] apart, at most [MAX_SAMPLES]. */
    fun samplePoints(path: RoutePath, from: Double, to: Double): List<LatLon> {
        val span = (to - from).coerceAtLeast(0.0)
        val count = minOf(MAX_SAMPLES, (span / SAMPLE_STEP_M).toInt() + 1)
        val spacing = if (count > 1) span / (count - 1) else 0.0
        return (0 until count).map { path.pointAt(from + it * spacing) }
    }

    /** The [places] near the road ahead of [from], nearest along the road first, each once. */
    fun ahead(path: RoutePath, places: List<Place>, from: Double): List<RoutePlace> =
        places.distinctBy { it.id }
            .mapNotNull { place ->
                val snap = path.snap(place.location, hint = null)
                if (snap.distanceM <= MAX_DETOUR_M && snap.along >= from - 20) {
                    RoutePlace(place, (snap.along - from).coerceAtLeast(0.0))
                } else {
                    null
                }
            }
            .sortedBy { it.distanceM }

    /** The [places] by distance from [destination]. */
    fun near(destination: LatLon, places: List<Place>): List<RoutePlace> =
        places.distinctBy { it.id }
            .map { RoutePlace(it, Geo.distanceM(destination, it.location)) }
            .sortedBy { it.distanceM }
}
