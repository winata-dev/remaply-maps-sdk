package com.remaply.maps.compose

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.remaply.maps.Remaply
import com.remaply.maps.compose.internal.ManeuverBanner
import com.remaply.maps.compose.internal.MapColors
import com.remaply.maps.compose.internal.MuteButton
import com.remaply.maps.compose.internal.NavigationSheet
import com.remaply.maps.compose.internal.RecenterButton
import com.remaply.maps.compose.internal.SpeedBadge
import com.remaply.maps.compose.internal.Speech
import com.remaply.maps.directions.Route
import com.remaply.maps.directions.TravelProfile
import com.remaply.maps.directions.Waypoint
import com.remaply.maps.directions.directionsErrorMessage
import com.remaply.maps.geo.LatLon
import com.remaply.maps.map.MapMarker
import com.remaply.maps.map.MapRoute
import com.remaply.maps.map.MarkerVariant
import com.remaply.maps.navigation.NavigationState
import com.remaply.maps.navigation.NavigationStatus
import com.remaply.maps.navigation.RemaplyNavigator
import kotlinx.coroutines.CancellationException

/**
 * A full-screen turn-by-turn navigation screen to [destination]: it asks for location permission
 * if needed, routes from the user's position (or [origin]), then guides with a maneuver banner,
 * voice instructions, a camera that follows the user, and automatic rerouting.
 *
 * ```kotlin
 * RemaplyNavigationView(
 *     destination = Waypoint("CWM Hospital", LatLon(-18.1351, 178.4351)),
 *     onExit = { navController.popBackStack() },
 * )
 * ```
 *
 * @param origin start here instead of the user's position. With [simulate], no location
 *   permission is needed at all.
 * @param simulate drive the route by itself instead of following GPS: for demos and testing.
 * @param onExit the user closed navigation (the X button, Back, or Done after arriving).
 * @param onArrive the user reached [destination].
 */
@Composable
fun RemaplyNavigationView(
    destination: Waypoint,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    origin: LatLon? = null,
    profile: TravelProfile = TravelProfile.CAR,
    simulate: Boolean = false,
    onArrive: () -> Unit = {},
) {
    val context = LocalContext.current
    val needsLocation = !(simulate && origin != null)
    var granted by remember { mutableStateOf(hasLocationPermission(context)) }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.any { it }
        denied = !granted
    }
    LaunchedEffect(Unit) {
        if (needsLocation && !granted) {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    val navigator = rememberNavigator()
    val state by navigator.state.collectAsState()
    var setup by remember { mutableStateOf<Setup>(Setup.Locating) }
    var attempt by remember { mutableIntStateOf(0) }
    val fix = if (granted && !state.isSimulating) rememberDeviceLocation(granted) else null
    val start = origin ?: fix?.location

    LaunchedEffect(start != null, profile, attempt) {
        if (start == null || state.isActive) return@LaunchedEffect
        setup = Setup.Routing
        setup = try {
            val route = Remaply.directions.route(listOf(start, destination.location), profile).first()
            navigator.start(route, listOf(Waypoint("Start", start), destination), profile, simulate)
            Setup.Ready
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Setup.Failed(directionsErrorMessage(e))
        }
    }
    LaunchedEffect(fix) { fix?.let(navigator::onLocation) }

    val current = when {
        needsLocation && denied -> Setup.Failed("Navigation needs your location. Allow location access in Settings.")
        else -> setup
    }
    NavigationScreen(navigator, state, current, modifier, onExit, onArrive, onRetry = { attempt++ })
}

/**
 * A full-screen turn-by-turn navigation screen along [route], for example one picked from
 * [Remaply.directions] alternatives. [waypoints] are the start, then the stops and destination of
 * the route, in order.
 */
@Composable
fun RemaplyNavigationView(
    route: Route,
    waypoints: List<Waypoint>,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    profile: TravelProfile = TravelProfile.CAR,
    simulate: Boolean = false,
    onArrive: () -> Unit = {},
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasLocationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.any { it }
    }
    val navigator = rememberNavigator()
    val state by navigator.state.collectAsState()
    LaunchedEffect(route) {
        navigator.start(route, waypoints, profile, simulate)
        if (!simulate && !granted) {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    val fix = if (granted && !simulate) rememberDeviceLocation(granted) else null
    LaunchedEffect(fix) { fix?.let(navigator::onLocation) }
    NavigationScreen(navigator, state, Setup.Ready, modifier, onExit, onArrive, onRetry = {})
}

private sealed interface Setup {
    data object Locating : Setup
    data object Routing : Setup
    data object Ready : Setup
    data class Failed(val message: String) : Setup
}

private fun hasLocationPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** A navigator that speaks its instructions, closed when it leaves the composition. */
@Composable
private fun rememberNavigator(): RemaplyNavigator {
    val context = LocalContext.current
    val navigator = remember { Remaply.createNavigator() }
    DisposableEffect(navigator) {
        val speech = Speech(context)
        navigator.speechListener = { speech.say(it) }
        onDispose {
            navigator.speechListener = null
            speech.shutdown()
            navigator.close()
        }
    }
    return navigator
}

@Composable
private fun NavigationScreen(
    navigator: RemaplyNavigator,
    state: NavigationState,
    setup: Setup,
    modifier: Modifier,
    onExit: () -> Unit,
    onArrive: () -> Unit,
    onRetry: () -> Unit,
) {
    val style = rememberMapStyle()
    var following by remember { mutableStateOf(true) }
    val exit = rememberUpdatedState {
        navigator.stop()
        onExit()
    }
    val arrived = state.status == NavigationStatus.ARRIVED
    LaunchedEffect(arrived) { if (arrived) onArrive() }
    BackHandler { exit.value() }
    KeepScreenOn()

    val density = LocalDensity.current
    var topPx by remember { mutableIntStateOf(0) }
    var bottomPx by remember { mutableIntStateOf(0) }
    val top = with(density) { topPx.toDp() }
    val bottom = with(density) { bottomPx.toDp() }

    Box(modifier.fillMaxSize()) {
        RemaplyMapView(
            styleJson = style.styleJson,
            modifier = Modifier.fillMaxSize(),
            markers = state.destinations.mapIndexed { index, waypoint ->
                val last = index == state.destinations.lastIndex
                MapMarker("destination-$index", waypoint.location, waypoint.label, active = last, variant = if (last) MarkerVariant.PIN else MarkerVariant.STOP)
            },
            routes = if (state.remainingLine.size >= 2) listOf(MapRoute("navigation", state.remainingLine, active = true)) else emptyList(),
            puck = state.puck,
            follow = following && state.puck != null,
            navigating = true,
            contentPadding = PaddingValues(top = top, bottom = bottom),
            onUserGesture = { if (!arrived) following = false },
        )

        if (setup !is Setup.Ready) {
            SetupCard(setup, onRetry = onRetry, onExit = exit.value, modifier = Modifier.align(Alignment.Center))
            return@Box
        }

        // Measured with the status bar, so the map keeps clear of both.
        Box(Modifier.align(Alignment.TopCenter).onSizeChanged { topPx = it.height }.windowInsetsPadding(WindowInsets.statusBars)) {
            ManeuverBanner(state)
        }
        Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { bottomPx = it.height }) {
            NavigationSheet(state, onExit = exit.value)
        }
        // Beside the panels, not counted in their size, so they do not move the follow camera.
        if (!arrived) {
            MuteButton(state.isMuted, navigator::setMuted, Modifier.align(Alignment.TopEnd).padding(top = top + 16.dp, end = 16.dp))
            if (state.speedKmh >= 0) {
                SpeedBadge(state.speedKmh, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = bottom + 16.dp))
            }
            if (!following) {
                RecenterButton({ following = true }, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = bottom + 28.dp))
            }
        }
        style.errorMessage?.let { MapErrorCard(it, Modifier.align(Alignment.Center)) }
    }
}

/** Before guidance starts: finding the user, finding the route, or why it could not. */
@Composable
private fun SetupCard(setup: Setup, onRetry: () -> Unit, onExit: () -> Unit, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface, modifier = modifier.padding(24.dp)) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (setup) {
                is Setup.Failed -> {
                    Text(setup.message, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = onExit) { Text("Close") }
                        Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = MapColors.NavigationBanner)) { Text("Try again") }
                    }
                }
                else -> {
                    CircularProgressIndicator(color = MapColors.NavigationBanner)
                    Text(if (setup == Setup.Routing) "Finding the route…" else "Finding your location…", fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
                }
            }
        }
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
