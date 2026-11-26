package com.remaply.maps.directions

import com.remaply.maps.geo.LatLon
import com.remaply.maps.api.RemaplyApiException
import com.remaply.maps.api.RemaplyClient
import com.remaply.maps.api.apiKeyErrorMessage
import com.remaply.maps.util.toUserMessage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Copy of the GET /v1/route contract (app/features/routing/schemas.py in the API).
// Change both together when the contract changes.

/** How you travel. [wire] is the API's `profile`. */
enum class TravelProfile(val wire: String, val label: String) {
    CAR("car", "Drive"),
    MOTORCYCLE("motorcycle", "Motorcycle"),
    FOOT("foot", "Walk"),
    BICYCLE("bicycle", "Cycle"),
    TRUCK("truck", "Truck"),
    ;

    companion object {
        /** The profiles offered in the directions panel, as in the web app. */
        val shown: List<TravelProfile> = listOf(CAR, MOTORCYCLE, FOOT, BICYCLE)
    }
}

@Serializable
data class RouteStep(
    /** `depart`, `turn_left`, `roundabout_enter`, `arrive`... A string so new values do not break the app. */
    val type: String,
    val instruction: String,
    @SerialName("distance_m") val distanceM: Double,
    @SerialName("duration_s") val durationS: Double,
    @SerialName("road_names") val roadNames: List<String> = emptyList(),
    /** Where the step starts. */
    val location: LatLon,
) {
    val maneuver: Maneuver get() = Maneuver.of(type)
}

@Serializable
data class RouteLeg(
    @SerialName("distance_m") val distanceM: Double,
    @SerialName("duration_s") val durationS: Double,
    /** Empty unless requested with `steps=true`, as this app does. */
    val steps: List<RouteStep> = emptyList(),
)

/** A GeoJSON LineString: `[lon, lat]` pairs. */
@Serializable
data class RouteGeometry(val type: String = "LineString", val coordinates: List<List<Double>>)

@Serializable
data class Route(
    @SerialName("distance_m") val distanceM: Double,
    @SerialName("duration_s") val durationS: Double,
    val geometry: RouteGeometry,
    /** One per pair of consecutive points. */
    val legs: List<RouteLeg>,
) {
    /** The line of the route as points. */
    val points: List<LatLon>
        get() = geometry.coordinates.mapNotNull { if (it.size >= 2) LatLon(lat = it[1], lon = it[0]) else null }

    /** The road the route spends the longest distance on, for "via Queens Road". Null without steps. */
    val mainRoad: String?
        get() {
            val byRoad = linkedMapOf<String, Double>()
            for (step in legs.flatMap { it.steps }) {
                val name = step.roadNames.firstOrNull() ?: continue
                byRoad[name] = (byRoad[name] ?: 0.0) + step.distanceM
            }
            return byRoad.maxByOrNull { it.value }?.key
        }
}

@Serializable
internal data class RouteResponse(val routes: List<Route>)

/** A start, stop or destination, as picked in the directions panel. */
data class Waypoint(val label: String, val location: LatLon)

class RemaplyDirections internal constructor(private val client: RemaplyClient) {
    /**
     * Routes through [points] in order, the best first. [alternatives] (0–2) only works for two
     * points. The key needs the `routing` scope.
     */
    @Throws(Exception::class)
    suspend fun route(points: List<LatLon>, profile: TravelProfile, alternatives: Int = 0): List<Route> =
        client.get(
            "/v1/route",
            mapOf(
                "points" to points.joinToString(";") { "${it.lat},${it.lon}" },
                "profile" to profile.wire,
                "alternatives" to alternatives.takeIf { it > 0 && points.size == 2 },
                "steps" to true,
                "geometry" to "geojson",
            ),
            RouteResponse.serializer(),
        ).routes

    companion object {
        /** Points per route allowed by the API (MAX_POINTS in routing/schemas.py). */
        const val MAX_POINTS = 10

        /** Other routes besides the best one (the API maximum). Only for two points. */
        const val MAX_ALTERNATIVES = 2
    }
}

/** The kind of turn of a step, for its icon. */
enum class Maneuver {
    DEPART, ARRIVE, STRAIGHT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, UTURN, SHARP_LEFT, LEFT, SLIGHT_LEFT,
    RAMP_RIGHT, RAMP_LEFT, KEEP_RIGHT, KEEP_LEFT, MERGE, ROUNDABOUT, FERRY, OTHER;

    /** A few words for the maneuver, as in "Then slight left in 1.4 km". */
    val shortLabel: String
        get() = when (this) {
            DEPART -> "head out"
            ARRIVE -> "arrive"
            STRAIGHT, OTHER -> "continue"
            SLIGHT_RIGHT -> "slight right"
            RIGHT -> "turn right"
            SHARP_RIGHT -> "sharp right"
            UTURN -> "U-turn"
            SHARP_LEFT -> "sharp left"
            LEFT -> "turn left"
            SLIGHT_LEFT -> "slight left"
            RAMP_RIGHT -> "ramp right"
            RAMP_LEFT -> "ramp left"
            KEEP_RIGHT -> "keep right"
            KEEP_LEFT -> "keep left"
            MERGE -> "merge"
            ROUNDABOUT -> "roundabout"
            FERRY -> "ferry"
        }

    companion object {
        fun of(type: String): Maneuver = when (type) {
            "depart" -> DEPART
            "arrive" -> ARRIVE
            "continue", "keep_straight" -> STRAIGHT
            "turn_slight_right" -> SLIGHT_RIGHT
            "turn_right" -> RIGHT
            "turn_sharp_right" -> SHARP_RIGHT
            "uturn" -> UTURN
            "turn_sharp_left" -> SHARP_LEFT
            "turn_left" -> LEFT
            "turn_slight_left" -> SLIGHT_LEFT
            "ramp", "ramp_right", "exit_right" -> RAMP_RIGHT
            "ramp_left", "exit_left" -> RAMP_LEFT
            "keep_right" -> KEEP_RIGHT
            "keep_left" -> KEEP_LEFT
            "merge", "merge_right", "merge_left" -> MERGE
            "roundabout_enter", "roundabout_exit" -> ROUNDABOUT
            "ferry_enter", "ferry_exit" -> FERRY
            else -> OTHER
        }
    }
}

/** Copy for a failed route request, as `errorMessage` in the web app's DirectionsPanel. */
fun directionsErrorMessage(error: Throwable): String = when (error) {
    is RemaplyApiException -> when (error.code) {
        "scope_not_allowed" -> "The API key has no routing scope. Add it in Remaply Console."
        "route_not_found" -> "No route connects these places for this way of travelling."
        "point_not_on_road" -> "A start or destination is too far from a road. Pick a point closer to one."
        "route_too_long" -> "This route is too long for this way of travelling."
        "routing_unavailable" -> "Directions are unavailable right now. Try again shortly."
        else -> apiKeyErrorMessage(error) ?: "Could not get directions. Please try again."
    }
    else -> error.toUserMessage("Could not get directions. Please try again.")
}
