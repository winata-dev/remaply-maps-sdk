package com.remaply.maps.util

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Display formatting shared by features, the same as the web app's `core/format.ts`. */
object Format {
    /** `850` → `850 m`, `1234` → `1.2 km`. */
    fun distance(meters: Double): String {
        val m = meters.coerceAtLeast(0.0)
        return if (m < 1000) "${m.roundToInt()} m" else "${oneDecimal(m / 1000)} km"
    }

    /**
     * Distance to the next maneuver, rounded the way a driver reads it: `450 m`, `80 m`,
     * `1.2 km`, `12 km`.
     */
    fun maneuverDistance(meters: Double): String {
        val m = meters.coerceAtLeast(0.0)
        return when {
            m < 100 -> "${(m / 10).roundToInt() * 10} m"
            m < 1000 -> "${(m / 50).roundToInt() * 50} m".let { if (it == "1000 m") "1 km" else it }
            m < 10_000 -> "${oneDecimal(m / 1000)} km"
            else -> "${(m / 1000).roundToInt()} km"
        }
    }

    /** For speech: `450 meters`, `1.5 kilometers`. */
    fun spokenDistance(meters: Double): String {
        val m = meters.coerceAtLeast(0.0)
        return when {
            m < 100 -> "${((m / 10).roundToInt() * 10).coerceAtLeast(10)} meters"
            m < 1000 -> "${(m / 50).roundToInt() * 50} meters".let { if (it == "1000 meters") "1 kilometer" else it }
            else -> oneDecimal(m / 1000).let { if (it == "1") "1 kilometer" else "$it kilometers" }
        }
    }

    /** `3720` → `1 h 2 min`, `90` → `2 min`. */
    fun duration(seconds: Double): String {
        val minutes = (seconds / 60).roundToInt().coerceAtLeast(1)
        if (minutes < 60) return "$minutes min"
        val hours = minutes / 60
        val rest = minutes % 60
        return if (rest > 0) "$hours h $rest min" else "$hours h"
    }

    /** Coordinates of a point picked on the map, as Google Maps labels a dropped pin. */
    fun coordinates(lat: Double, lon: Double, decimals: Int = 5): String =
        "${fixed(lat, decimals)}, ${fixed(lon, decimals)}"

    /** `1.25` → `1.3`, `2.0` → `2`. */
    private fun oneDecimal(value: Double): String {
        val tenths = (value * 10).roundToLong()
        return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${abs(tenths % 10)}"
    }

    /** Fixed decimals without platform formatters (String.format is JVM only). */
    fun fixed(value: Double, decimals: Int): String {
        var factor = 1L
        repeat(decimals) { factor *= 10 }
        val scaled = (abs(value) * factor).roundToLong()
        val whole = scaled / factor
        val fraction = (scaled % factor).toString().padStart(decimals, '0')
        val sign = if (value < 0 && scaled != 0L) "-" else ""
        return if (decimals == 0) "$sign$whole" else "$sign$whole.$fraction"
    }
}
