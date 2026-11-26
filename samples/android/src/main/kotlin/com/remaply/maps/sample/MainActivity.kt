package com.remaply.maps.sample

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.remaply.maps.Remaply
import com.remaply.maps.compose.RemaplyMap
import com.remaply.maps.compose.RemaplyNavigationView
import com.remaply.maps.compose.rememberDeviceLocation
import com.remaply.maps.directions.Waypoint
import com.remaply.maps.geo.LatLon
import com.remaply.maps.map.MapFocus
import com.remaply.maps.map.MapMarker
import com.remaply.maps.search.Place

/**
 * The Remaply Maps SDK in one screen: the map, place search, and navigation to the picked place.
 * Everything Remaply comes from the SDK; this file is only the screen around it.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme { SampleScreen() } }
    }
}

private data class Trip(val destination: Waypoint, val origin: LatLon?, val simulate: Boolean)

@Composable
private fun SampleScreen() {
    var trip by remember { mutableStateOf<Trip?>(null) }
    trip?.let { current ->
        RemaplyNavigationView(
            destination = current.destination,
            origin = current.origin,
            simulate = current.simulate,
            onExit = { trip = null },
        )
        return
    }

    // Location, for the blue dot and for searching near the user.
    var permissionAsked by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissionAsked++ }
    LaunchedEffect(Unit) {
        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    val myLocation = rememberDeviceLocation(permissionAsked)

    // Search as you type, from the SDK. Closed when the screen goes away.
    val search = remember { Remaply.createSearchController(8) }
    DisposableEffect(search) { onDispose { search.close() } }
    val results by search.state.collectAsState()

    var selected by remember { mutableStateOf<Place?>(null) }
    var focus by remember { mutableStateOf<MapFocus?>(null) }
    var center by remember { mutableStateOf<LatLon?>(null) }

    Box(Modifier.fillMaxSize()) {
        RemaplyMap(
            modifier = Modifier.fillMaxSize(),
            markers = (selected?.let { listOf(it) } ?: results.results).map { MapMarker(it.id, it.location, it.name, active = it.id == selected?.id) },
            showUserLocation = true,
            focus = focus,
            onMarkerClick = { id -> results.results.firstOrNull { it.id == id }?.let { selected = it; focus = MapFocus.Point(it.location) } },
            onCameraIdle = { camera ->
                center = camera.center
                search.setMapCenter(camera.center)
            },
        )

        Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(12.dp)) {
            Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 4.dp) {
                OutlinedTextField(
                    value = results.text,
                    onValueChange = { selected = null; search.setText(it) },
                    placeholder = { Text("Search places") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (selected == null && results.results.isNotEmpty()) {
                Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 4.dp, modifier = Modifier.padding(top = 8.dp)) {
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        itemsIndexed(results.results) { _, place ->
                            Column(
                                Modifier.fillMaxWidth().clickable { selected = place; focus = MapFocus.Point(place.location) }.padding(16.dp),
                            ) {
                                Text(place.name, fontWeight = FontWeight.SemiBold)
                                Text(place.formattedAddress, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            results.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
        }

        selected?.let { place ->
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            ) {
                Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(place.name, style = MaterialTheme.typography.titleLarge)
                    Text(place.formattedAddress, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val destination = Waypoint(place.name, place.location)
                        Button(onClick = { trip = Trip(destination, origin = null, simulate = false) }) { Text("Navigate") }
                        // A simulated drive from the user's position: it drives itself, no GPS needed after the start.
                        OutlinedButton(onClick = { trip = Trip(destination, origin = myLocation?.location, simulate = true) }) { Text("Simulate") }
                        OutlinedButton(onClick = { selected = null }) { Text("Close") }
                    }
                }
            }
        }
    }
}
