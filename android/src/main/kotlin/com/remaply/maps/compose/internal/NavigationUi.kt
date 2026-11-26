package com.remaply.maps.compose.internal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remaply.maps.navigation.NavigationState
import com.remaply.maps.navigation.NavigationStatus
import com.remaply.maps.util.Format
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/** The maneuver banner: distance and road of the next turn, then the turn after it. */
@Composable
internal fun ManeuverBanner(state: NavigationState, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Surface(color = MapColors.NavigationBanner, contentColor = Color.White, shape = RoundedCornerShape(22.dp), shadowElevation = 8.dp) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        state.status == NavigationStatus.ARRIVED -> {
                            Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.width(18.dp))
                            Text(state.destinations.lastOrNull()?.label ?: "You have arrived", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                        state.status == NavigationStatus.REROUTING || state.isWaitingForLocation -> {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.width(18.dp))
                            Text(
                                if (state.status == NavigationStatus.REROUTING) "Finding a new route…" else "Waiting for your location…",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        else -> {
                            Icon(state.nextStep?.maneuver?.icon ?: Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(60.dp))
                            Spacer(Modifier.width(18.dp))
                            Column {
                                Text(Format.maneuverDistance(state.distanceToNextStepM), fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 42.sp)
                                Text(state.bannerTitle, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                val then = state.thenStep
                if (then != null && state.status == NavigationStatus.NAVIGATING && !state.isWaitingForLocation) {
                    Row(
                        Modifier.fillMaxWidth().background(MapColors.NavigationBannerDark).padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Then", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        Icon(then.maneuver.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("${then.maneuver.shortLabel} in ${Format.maneuverDistance(state.thenDistanceM)}", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        state.errorMessage?.let { Notice(it, isError = true) }
        state.reachedStop?.let { Notice("Arrived at ${it.label}") }
    }
}

/** A white pill under the banner, for messages. */
@Composable
private fun Notice(text: String, isError: Boolean = false) {
    Surface(shape = RoundedCornerShape(50), shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(top = 10.dp)) {
        Text(
            text,
            Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            fontWeight = FontWeight.SemiBold,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Round white button floating on the map. */
@Composable
internal fun MapRoundButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, modifier = modifier.size(58.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = contentDescription) }
    }
}

@Composable
internal fun MuteButton(muted: Boolean, onMute: (Boolean) -> Unit, modifier: Modifier = Modifier) = MapRoundButton(
    icon = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
    contentDescription = if (muted) "Unmute" else "Mute",
    onClick = { onMute(!muted) },
    modifier = modifier,
)

/** Current speed from GPS. No speed limits are known, so it is never shown as speeding. */
@Composable
internal fun SpeedBadge(speedKmh: Double, modifier: Modifier = Modifier) {
    Box(modifier.size(88.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, modifier = Modifier.size(76.dp)) {
            Column(
                Modifier.border(3.dp, Color(0xFF5F6368), CircleShape),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("${speedKmh.roundToInt()}", fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
                Text("km/h", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun RecenterButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, modifier = modifier) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Navigation, contentDescription = null, tint = MapColors.Route)
            Spacer(Modifier.width(8.dp))
            Text("Re-center", fontWeight = FontWeight.SemiBold, color = MapColors.Route)
        }
    }
}

/** The navigation sheet: exit, time left and arrival time. The handle opens the list of the turns ahead. */
@Composable
internal fun NavigationSheet(
    state: NavigationState,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 16.dp)) {
            Box(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(top = 10.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(40.dp, 5.dp).clip(RoundedCornerShape(50)).background(Color(0xFFD0D3D6)))
            }
            if (state.status == NavigationStatus.ARRIVED) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(state.destinations.lastOrNull()?.label ?: "Destination", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("You have arrived.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onExit, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MapColors.NavigationBanner)) { Text("Done") }
                }
                return@Column
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = onExit, shape = CircleShape, color = MapColors.ExitBackground, modifier = Modifier.size(60.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, contentDescription = "Exit navigation", tint = MapColors.Exit, modifier = Modifier.size(28.dp))
                    }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (state.isSimulating) {
                        Text("SIMULATED DRIVE", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(Format.duration(state.durationRemainingS), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MapColors.Eta)
                    val eta = LocalTime.now().plusSeconds(state.durationRemainingS.toLong()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
                    Text(
                        "${Format.distance(state.distanceRemainingM)} · arrive $eta",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(60.dp))
            }
            if (expanded) UpcomingSteps(state)
        }
    }
}

@Composable
private fun UpcomingSteps(state: NavigationState) {
    Column(Modifier.padding(top = 12.dp)) {
        HorizontalDivider()
        LazyColumn(Modifier.heightIn(max = 280.dp)) {
            itemsIndexed(state.upcomingSteps) { index, step ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(step.maneuver.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(16.dp))
                    Text(step.instruction, modifier = Modifier.weight(1f))
                    // How far to this turn: from the user for the first, else the length of the step before it.
                    val distance = if (index == 0) state.distanceToNextStepM else state.upcomingSteps[index - 1].distanceM
                    Text(
                        Format.maneuverDistance(distance),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}
