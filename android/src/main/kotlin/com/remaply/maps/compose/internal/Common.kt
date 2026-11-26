package com.remaply.maps.compose.internal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.RampLeft
import androidx.compose.material.icons.filled.RampRight
import androidx.compose.material.icons.filled.RoundaboutRight
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.remaply.maps.directions.Maneuver
import com.remaply.maps.directions.TravelProfile

/** Colours that match the map: route blue, destination red, navigation green. */
internal object MapColors {
    val Route = Color(0xFF1A73E8)
    val Destination = Color(0xFFD93025)
    val NavigationBanner = Color(0xFF2A5B45)
    val NavigationBannerDark = Color(0xFF214A38)
    val Eta = Color(0xFF256B47)
    val Exit = Color(0xFFC5221F)
    val ExitBackground = Color(0xFFFCE8E6)
}

internal val Maneuver.icon: ImageVector
    get() = when (this) {
        Maneuver.DEPART -> Icons.Filled.Navigation
        Maneuver.ARRIVE -> Icons.Filled.Flag
        Maneuver.STRAIGHT, Maneuver.OTHER -> Icons.Filled.Straight
        Maneuver.SLIGHT_RIGHT, Maneuver.KEEP_RIGHT -> Icons.Filled.TurnSlightRight
        Maneuver.RIGHT -> Icons.Filled.TurnRight
        Maneuver.SHARP_RIGHT -> Icons.Filled.TurnSharpRight
        Maneuver.UTURN -> Icons.Filled.UTurnLeft
        Maneuver.SHARP_LEFT -> Icons.Filled.TurnSharpLeft
        Maneuver.LEFT -> Icons.Filled.TurnLeft
        Maneuver.SLIGHT_LEFT, Maneuver.KEEP_LEFT -> Icons.Filled.TurnSlightLeft
        Maneuver.RAMP_RIGHT -> Icons.Filled.RampRight
        Maneuver.RAMP_LEFT -> Icons.Filled.RampLeft
        Maneuver.MERGE -> Icons.AutoMirrored.Filled.MergeType
        Maneuver.ROUNDABOUT -> Icons.Filled.RoundaboutRight
        Maneuver.FERRY -> Icons.Filled.DirectionsBoat
    }

internal val TravelProfile.icon: ImageVector
    get() = when (this) {
        TravelProfile.CAR -> Icons.Filled.DirectionsCar
        TravelProfile.MOTORCYCLE -> Icons.Filled.TwoWheeler
        TravelProfile.FOOT -> Icons.AutoMirrored.Filled.DirectionsWalk
        TravelProfile.BICYCLE -> Icons.AutoMirrored.Filled.DirectionsBike
        TravelProfile.TRUCK -> Icons.Filled.LocalShipping
    }
