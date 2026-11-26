package com.remaply.maps.geo

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A point on Earth, as the Remaply API sends it (`{"lat": ..., "lon": ...}`). */
@Serializable
data class LatLon(val lat: Double, val lon: Double)

/** Geometry helpers shared by the map, directions and navigation. Distances are in metres. */
object Geo {
    const val EARTH_RADIUS_M = 6_371_000.0
    private const val RAD = PI / 180.0

    /** Great-circle distance (haversine). */
    fun distanceM(a: LatLon, b: LatLon): Double {
        val dLat = (b.lat - a.lat) * RAD
        val dLon = (b.lon - a.lon) * RAD
        val h = sin(dLat / 2).let { it * it } +
            cos(a.lat * RAD) * cos(b.lat * RAD) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Initial bearing from [a] to [b], degrees clockwise from north, 0 until 360. */
    fun bearingDeg(a: LatLon, b: LatLon): Double {
        val lat1 = a.lat * RAD
        val lat2 = b.lat * RAD
        val dLon = (b.lon - a.lon) * RAD
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return normalizeDeg(atan2(y, x) / RAD)
    }

    /** The point [fraction] (0..1) of the way from [a] to [b]. Linear: fine for road segments. */
    fun interpolate(a: LatLon, b: LatLon, fraction: Double): LatLon {
        val t = fraction.coerceIn(0.0, 1.0)
        return LatLon(a.lat + (b.lat - a.lat) * t, a.lon + wrapDeltaLon(b.lon - a.lon) * t)
            .let { it.copy(lon = wrapLon(it.lon)) }
    }

    /**
     * Where [p] falls on segment [a]-[b]: the fraction along it (0..1) and the distance from [p]
     * to that point. Uses a local flat projection around [p], which is exact enough for the
     * few hundred metres a road segment spans.
     */
    fun projectOnSegment(p: LatLon, a: LatLon, b: LatLon): SegmentProjection {
        val kx = cos(p.lat * RAD) * RAD * EARTH_RADIUS_M
        val ky = RAD * EARTH_RADIUS_M
        val ax = wrapDeltaLon(a.lon - p.lon) * kx
        val ay = (a.lat - p.lat) * ky
        val bx = wrapDeltaLon(b.lon - p.lon) * kx
        val by = (b.lat - p.lat) * ky
        val dx = bx - ax
        val dy = by - ay
        val lengthSq = dx * dx + dy * dy
        val t = if (lengthSq == 0.0) 0.0 else ((-ax) * dx + (-ay) * dy) / lengthSq
        val clamped = t.coerceIn(0.0, 1.0)
        val x = ax + dx * clamped
        val y = ay + dy * clamped
        return SegmentProjection(fraction = clamped, distanceM = sqrt(x * x + y * y))
    }

    /** Smallest difference between two bearings, 0 until 180. */
    fun angleDifferenceDeg(a: Double, b: Double): Double {
        val d = normalizeDeg(a - b)
        return if (d > 180) 360 - d else d
    }

    fun normalizeDeg(deg: Double): Double = ((deg % 360) + 360) % 360

    /** Longitude back into -180..180, after crossing the antimeridian. */
    fun wrapLon(lon: Double): Double = ((((lon + 180) % 360) + 360) % 360) - 180

    /** A longitude difference the short way round, -180..180. */
    private fun wrapDeltaLon(delta: Double): Double = wrapLon(delta)
}

data class SegmentProjection(val fraction: Double, val distanceM: Double)
