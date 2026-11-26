package com.remaply.maps.navigation

import com.remaply.maps.directions.RouteStep
import com.remaply.maps.directions.TravelProfile
import com.remaply.maps.util.Format

/**
 * Decides what to say and when: once early ("In 400 meters, turn right onto Rewa Street.") when
 * the step before is long enough for it, and once just before the maneuver ("Turn right onto
 * Rewa Street."). Each prompt is said once per route.
 */
internal class VoicePrompts(private val profile: TravelProfile) {
    private val said = mutableSetOf<Pair<Int, Phase>>()

    private enum class Phase { EARLY, NOW }

    /** The first thing said: the depart instruction, and the next one when it comes soon after. */
    fun departure(steps: List<RouteStep>, distanceToNextM: Double): String? {
        val first = steps.firstOrNull() ?: return null
        val next = steps.getOrNull(1)
        said += 0 to Phase.EARLY
        said += 0 to Phase.NOW
        if (next == null || next.type == "arrive") return first.instruction
        return if (distanceToNextM <= earlyDistanceM) {
            said += 1 to Phase.EARLY
            "${first.instruction} Then, in ${Format.spokenDistance(distanceToNextM)}, ${lowerFirst(next.instruction)}"
        } else {
            first.instruction
        }
    }

    /** What to say for [progress], or null. Arrival is said by the session, not here. */
    fun promptFor(progress: RouteProgress, steps: List<RouteStep>, stepLength: (Int) -> Double, speedMps: Double): String? {
        val nextIndex = progress.stepIndex + 1
        val next = steps.getOrNull(nextIndex) ?: return null
        if (next.type == "arrive") return null
        val distance = progress.distanceToNextStepM
        val now = nowDistanceM(speedMps)
        if (distance <= now) {
            if (!said.add(nextIndex to Phase.NOW)) return null
            said += nextIndex to Phase.EARLY
            val then = steps.getOrNull(nextIndex + 1)
            // Two maneuvers close together: say both, as navigation apps do.
            return if (then != null && then.type != "arrive" && stepLength(nextIndex) < 60 && !next.type.startsWith("roundabout")) {
                said += (nextIndex + 1) to Phase.EARLY
                "${next.instruction} Then ${lowerFirst(then.instruction)}"
            } else {
                next.instruction
            }
        }
        // Only when the step before is long enough for an early prompt to mean something.
        if (distance <= earlyDistanceM && distance > now + 40 && stepLength(progress.stepIndex) > earlyDistanceM * 0.7) {
            if (!said.add(nextIndex to Phase.EARLY)) return null
            return "In ${Format.spokenDistance(distance)}, ${lowerFirst(next.instruction)}"
        }
        return null
    }

    private val earlyDistanceM: Double
        get() = when (profile) {
            TravelProfile.FOOT -> 80.0
            TravelProfile.BICYCLE -> 150.0
            else -> 400.0
        }

    /** About five seconds before the maneuver at the current speed, never closer than a minimum. */
    private fun nowDistanceM(speedMps: Double): Double {
        val minimum = when (profile) {
            TravelProfile.FOOT -> 15.0
            TravelProfile.BICYCLE -> 30.0
            else -> 60.0
        }
        return if (speedMps > 0) maxOf(minimum, speedMps * 5) else minimum
    }

    private fun lowerFirst(text: String): String = text.replaceFirstChar { it.lowercase() }
}
