package com.remaply.maps.compose

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.remaply.maps.navigation.LocationFix

/**
 * The device position from the platform LocationManager (no Google Play services needed): GPS
 * when available, the network provider for a quick first fix. Needs the app to hold
 * ACCESS_FINE_LOCATION or ACCESS_COARSE_LOCATION; does nothing without.
 *
 * In Compose, [rememberDeviceLocation] is simpler.
 */
class DeviceLocation(context: Context) {
    private val context = context.applicationContext
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var listener: LocationListener? = null

    val hasPermission: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    val isEnabled: Boolean
        get() = runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }
            .getOrDefault(false)

    /** Updates about once a second, on the main thread, until [stop]. Does nothing without permission. */
    @SuppressLint("MissingPermission")
    fun start(onFix: (LocationFix) -> Unit) {
        if (listener != null || !hasPermission) return
        var lastGpsAt = 0L
        val l = LocationListener { location ->
            // Prefer GPS: ignore network fixes while GPS fixes keep coming.
            val isGps = location.provider == LocationManager.GPS_PROVIDER
            if (isGps) lastGpsAt = location.time else if (location.time - lastGpsAt < 10_000) return@LocationListener
            onFix(location.toFix())
        }
        listener = l
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            if (runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)) {
                manager.requestLocationUpdates(provider, 1_000L, 0f, l, Looper.getMainLooper())
            }
        }
        lastKnown()?.let(onFix)
    }

    fun stop() {
        listener?.let { manager.removeUpdates(it) }
        listener = null
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): LocationFix? {
        if (!hasPermission) return null
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.toFix()
    }

    private fun Location.toFix() = LocationFix(
        lat = latitude,
        lon = longitude,
        accuracyM = if (hasAccuracy()) accuracy.toDouble() else -1.0,
        courseDeg = if (hasBearing() && hasSpeed() && speed > 0.5f) bearing.toDouble() else -1.0,
        speedMps = if (hasSpeed()) speed.toDouble() else -1.0,
        // Monotonic, so the session's timers do not jump with the wall clock.
        timestampMs = elapsedRealtimeNanos / 1_000_000,
    )
}

/**
 * The device's latest position while this is in the composition, or null before the first fix
 * or without location permission (this does not ask for it). [permissionKey]: change it after the
 * user grants permission, to start listening.
 */
@Composable
fun rememberDeviceLocation(permissionKey: Any? = null): LocationFix? {
    val context = LocalContext.current
    var fix by remember { mutableStateOf<LocationFix?>(null) }
    DisposableEffect(context, permissionKey) {
        val location = DeviceLocation(context)
        location.start { fix = it }
        onDispose { location.stop() }
    }
    return fix
}
