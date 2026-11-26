package com.remaply.maps.compose

import android.graphics.PointF
import android.graphics.RectF
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.remaply.maps.Remaply
import com.remaply.maps.compose.internal.MapImages
import com.remaply.maps.compose.internal.MapLibreSetup
import com.remaply.maps.geo.Geo
import com.remaply.maps.geo.LatLon
import com.remaply.maps.map.MapCamera
import com.remaply.maps.map.MapFocus
import com.remaply.maps.map.MapGeometry
import com.remaply.maps.map.MapMarker
import com.remaply.maps.map.MapPuck
import com.remaply.maps.map.MapRoute
import com.remaply.maps.map.MapSettings
import com.remaply.maps.map.MapStyleState
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.color
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.interpolate
import org.maplibre.android.style.expressions.Expression.linear
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.switchCase
import org.maplibre.android.style.expressions.Expression.toBool
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * The Remaply map: MapLibre Native showing Remaply's map style and tiles, plus what you pass in:
 * markers, route lines and the user's position. It loads the style by itself, with the API key the
 * SDK found (see docs/api-key.md).
 *
 * ```kotlin
 * RemaplyMap(
 *     modifier = Modifier.fillMaxSize(),
 *     markers = listOf(MapMarker("hospital", LatLon(-18.1351, 178.4351), "CWM Hospital")),
 *     onMarkerClick = { id -> ... },
 * )
 * ```
 *
 * @param initialCamera where the map opens. Only read once.
 * @param markers pins (and start/stop rings) to draw. The `active` one is drawn red, on top.
 * @param routes lines to draw, such as routes from [com.remaply.maps.Remaply.directions]. The
 *   `active` one is drawn blue, the others grey behind it.
 * @param puck the user's position to draw. Null: none, unless [showUserLocation].
 * @param showUserLocation draw the device's position as a blue dot when the app has location
 *   permission (the map does not ask for it). Ignored when [puck] is given.
 * @param focus move the camera: a new [MapFocus] object flies to a point or fits an area.
 * @param follow keep the camera on [puck], rotated and tilted along its bearing (navigation).
 * @param navigating navigation mode: building numbers from the navigation camera's zoom, no compass,
 *   and the attribution moved clear of a speed badge at the bottom left.
 * @param contentPadding space covered by your own panels: fitted areas and the follow camera keep
 *   clear of it.
 * @param onCameraIdle called when the camera stops moving, also once after the map has loaded.
 * @param onUserGesture the user moved the map by hand, e.g. to leave a follow camera.
 */
@Composable
fun RemaplyMap(
    modifier: Modifier = Modifier,
    initialCamera: MapCamera = MapSettings.initialCamera,
    markers: List<MapMarker> = emptyList(),
    routes: List<MapRoute> = emptyList(),
    puck: MapPuck? = null,
    showUserLocation: Boolean = false,
    focus: MapFocus? = null,
    follow: Boolean = false,
    navigating: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    onMapClick: ((LatLon) -> Unit)? = null,
    onMapLongClick: ((LatLon) -> Unit)? = null,
    onMarkerClick: ((String) -> Unit)? = null,
    onRouteClick: ((String) -> Unit)? = null,
    onCameraIdle: ((MapCamera) -> Unit)? = null,
    onUserGesture: (() -> Unit)? = null,
) {
    val style = rememberMapStyle()
    val userLocation = if (showUserLocation && puck == null) rememberDeviceLocation() else null
    Box(modifier) {
        RemaplyMapView(
            styleJson = style.styleJson,
            modifier = Modifier.matchParentSize(),
            initialCamera = initialCamera,
            markers = markers,
            routes = routes,
            puck = puck ?: userLocation?.let { MapPuck(it.location, -1.0, it.accuracyM) },
            focus = focus,
            follow = follow,
            navigating = navigating,
            contentPadding = contentPadding,
            onMapClick = onMapClick,
            onMapLongClick = onMapLongClick,
            onMarkerClick = onMarkerClick,
            onRouteClick = onRouteClick,
            onCameraIdle = onCameraIdle,
            onUserGesture = onUserGesture,
        )
        style.errorMessage?.let { message -> MapErrorCard(message, Modifier.align(Alignment.Center)) }
    }
}

/** The map style, loaded once per composition and kept across recompositions. */
@Composable
internal fun rememberMapStyle(): MapStyleState {
    val controller = remember { Remaply.createMapStyleController() }
    DisposableEffect(controller) {
        controller.load()
        onDispose { controller.close() }
    }
    return controller.state.collectAsState().value
}

@Composable
internal fun MapErrorCard(message: String, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        modifier = modifier.padding(24.dp),
    ) {
        Text(message, Modifier.padding(16.dp))
    }
}

/** The map without style loading, for screens that load the style themselves. */
@Composable
internal fun RemaplyMapView(
    styleJson: String?,
    modifier: Modifier = Modifier,
    initialCamera: MapCamera = MapSettings.initialCamera,
    markers: List<MapMarker> = emptyList(),
    routes: List<MapRoute> = emptyList(),
    puck: MapPuck? = null,
    focus: MapFocus? = null,
    follow: Boolean = false,
    navigating: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    onMapClick: ((LatLon) -> Unit)? = null,
    onMapLongClick: ((LatLon) -> Unit)? = null,
    onMarkerClick: ((String) -> Unit)? = null,
    onRouteClick: ((String) -> Unit)? = null,
    onCameraIdle: ((MapCamera) -> Unit)? = null,
    onUserGesture: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val callbacks = rememberUpdatedState(
        MapCallbacks(onMapClick, onMapLongClick, onMarkerClick, onRouteClick, onCameraIdle, onUserGesture),
    )
    val renderer = remember {
        MapLibreSetup.ensure(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .camera(initialCamera.toCameraPosition())
            .logoEnabled(false)
        MapRenderer(MapView(context, options), context.resources.displayMetrics.density) { callbacks.value }
    }

    DisposableEffect(lifecycle, renderer) {
        val view = renderer.mapView
        view.onCreate(null)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            view.onStop()
            view.onDestroy()
        }
    }

    val padding = with(density) {
        intArrayOf(
            contentPadding.calculateLeftPadding(layoutDirection).roundToPx(),
            contentPadding.calculateTopPadding().roundToPx(),
            contentPadding.calculateRightPadding(layoutDirection).roundToPx(),
            contentPadding.calculateBottomPadding().roundToPx(),
        )
    }

    LaunchedEffect(styleJson) { styleJson?.let(renderer::setStyle) }
    val style = renderer.style
    LaunchedEffect(style, markers) { if (style != null) renderer.setMarkers(markers) }
    LaunchedEffect(style, routes) { if (style != null) renderer.setRoutes(routes) }
    LaunchedEffect(style, puck) { if (style != null) renderer.setPuck(puck) }
    LaunchedEffect(style, navigating) { if (style != null) renderer.setNavigating(navigating, padding) }
    LaunchedEffect(style, padding.toList()) { if (style != null) renderer.setOrnamentPadding(padding) }
    // Before focus: leaving navigation turns the follow camera off, then the route is fitted.
    LaunchedEffect(style, follow, puck) { if (style != null) renderer.follow(if (follow) puck else null, padding) }
    // Again when the panels change size: a route fitted before its sheet appeared would end up under it.
    LaunchedEffect(style, focus, padding.toList()) { if (style != null && focus != null) renderer.focus(focus, padding) }

    AndroidView(factory = { renderer.mapView }, modifier = modifier)
}

private data class MapCallbacks(
    val onMapClick: ((LatLon) -> Unit)?,
    val onMapLongClick: ((LatLon) -> Unit)?,
    val onMarkerClick: ((String) -> Unit)?,
    val onRouteClick: ((String) -> Unit)?,
    val onCameraIdle: ((MapCamera) -> Unit)?,
    val onUserGesture: (() -> Unit)?,
)

/** Owns the MapLibre map and the app's sources and layers on top of the style. */
private class MapRenderer(
    val mapView: MapView,
    private val density: Float,
    private val callbacks: () -> MapCallbacks,
) {
    var style by mutableStateOf<Style?>(null)
        private set
    private var map: MapLibreMap? = null
    private var pendingStyle: String? = null
    private var loadedStyle: String? = null
    private var following = false
    private var lastFocus: MapFocus? = null
    private var navigating = false

    init {
        mapView.getMapAsync { map ->
            this.map = map
            map.uiSettings.isAttributionEnabled = true
            map.uiSettings.isRotateGesturesEnabled = true
            map.addOnMapClickListener { handleClick(map, it) }
            map.addOnMapLongClickListener { latLng ->
                callbacks().onMapLongClick?.let { it(latLng.toLatLon()); true } ?: false
            }
            map.addOnCameraIdleListener {
                val camera = map.cameraPosition
                val target = camera.target ?: return@addOnCameraIdleListener
                callbacks().onCameraIdle?.invoke(MapCamera(target.toLatLon(), camera.zoom, camera.bearing, camera.tilt))
            }
            map.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) callbacks().onUserGesture?.invoke()
            }
            pendingStyle?.let(::setStyle)
        }
    }

    fun setStyle(json: String) {
        val map = map ?: run { pendingStyle = json; return }
        if (json == loadedStyle) return
        loadedStyle = json
        map.setStyle(Style.Builder().fromJson(json)) { loaded ->
            addAppLayers(loaded)
            style = loaded
        }
    }

    fun setMarkers(markers: List<MapMarker>) {
        // The active marker last, so it is drawn above the others.
        val features = markers.sortedBy { it.active }.map { marker ->
            Feature.fromGeometry(Point.fromLngLat(marker.location.lon, marker.location.lat)).apply {
                addStringProperty("id", marker.id)
                addBooleanProperty("active", marker.active)
                addStringProperty("variant", marker.variant.name.lowercase())
            }
        }
        source(MARKERS)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    fun setRoutes(routes: List<MapRoute>) {
        // The active route last, so it is drawn on top.
        val features = routes.sortedBy { it.active }.filter { it.points.size >= 2 }.map { route ->
            val line = LineString.fromLngLats(MapGeometry.unwrapLongitudes(route.points).map { Point.fromLngLat(it.lon, it.lat) })
            Feature.fromGeometry(line).apply {
                addStringProperty("id", route.id)
                addBooleanProperty("active", route.active)
            }
        }
        source(ROUTES)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    fun setPuck(puck: MapPuck?) {
        val features = listOfNotNull(
            puck?.let {
                Feature.fromGeometry(Point.fromLngLat(it.location.lon, it.location.lat)).apply {
                    addStringProperty("image", if (it.bearing >= 0) MapImages.PUCK_ARROW else MapImages.PUCK_DOT)
                    addNumberProperty("bearing", it.bearing.coerceAtLeast(0.0))
                }
            },
        )
        source(PUCK)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    /** Navigation mode on or off: see the `navigating` parameter of [RemaplyMap]. */
    fun setNavigating(on: Boolean, padding: IntArray) {
        navigating = on
        map?.uiSettings?.isCompassEnabled = !on
        setOrnamentPadding(padding)
        setNavigationLabels(on)
    }

    /** Swap the building-number layers for their navigation copies, or back. */
    private fun setNavigationLabels(on: Boolean) {
        val style = style ?: return
        val suffix = MapSettings.NAVIGATION_LAYER_SUFFIX
        for (layer in style.layers) {
            val visible = when {
                layer.id.endsWith(suffix) -> on
                style.getLayer(layer.id + suffix) != null -> !on
                else -> continue
            }
            layer.setProperties(PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE))
        }
    }

    fun setOrnamentPadding(padding: IntArray) {
        val ui = map?.uiSettings ?: return
        val gap = (8 * density).toInt()
        // While navigating, beside the speed badge at the bottom left.
        val start = if (navigating) (108 * density).toInt() else gap
        ui.setAttributionMargins(padding[0] + start, 0, 0, padding[3] + gap)
        ui.setCompassMargins(0, padding[1] + gap, padding[2] + gap, 0)
    }

    fun focus(focus: MapFocus, padding: IntArray) {
        val map = map ?: return
        if (following) return
        // A point is flown to once; an area is fitted again when the panels change size.
        if (focus === lastFocus && focus is MapFocus.Point) return
        lastFocus = focus
        when (focus) {
            is MapFocus.Point -> {
                // Centred in the part of the map not covered by panels.
                val camera = CameraPosition.Builder()
                    .target(focus.location.toLatLng())
                    .zoom(focus.zoom ?: maxOf(map.cameraPosition.zoom, 15.0))
                    .padding(padding[0].toDouble(), padding[1].toDouble(), padding[2].toDouble(), padding[3].toDouble())
                    .build()
                map.animateCamera(CameraUpdateFactory.newCameraPosition(camera), FLY_MS)
            }
            is MapFocus.Area -> {
                val b = focus.bounds
                if (b.east - b.west < 1e-6 && b.north - b.south < 1e-6) {
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(b.south, b.west), 15.0), FLY_MS)
                    return
                }
                val gap = (32 * density).toInt()
                // Fitted for a flat, north-up map: computed for the current (maybe tilted, rotated
                // navigation) camera it would not fit once flattened.
                val fitted = map.getCameraForLatLngBounds(
                    LatLngBounds.from(b.north, b.east, b.south, b.west),
                    intArrayOf(padding[0] + gap, padding[1] + gap, padding[2] + gap, padding[3] + gap),
                    0.0,
                    0.0,
                ) ?: return
                // Not closer than street level, as `maxZoom: 16` in the web app.
                val camera = CameraPosition.Builder(fitted).zoom(minOf(fitted.zoom, 16.0)).build()
                map.animateCamera(CameraUpdateFactory.newCameraPosition(camera), FLY_MS)
            }
        }
    }

    /** Keep the camera on [puck] while navigating; null leaves the follow camera, back to a flat map. */
    fun follow(puck: MapPuck?, padding: IntArray) {
        val map = map ?: return
        if (puck == null) {
            if (following) {
                following = false
                val current = map.cameraPosition
                map.animateCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder(current).tilt(0.0).bearing(0.0).padding(0.0, 0.0, 0.0, 0.0).build(),
                    ),
                    FLY_MS,
                )
            }
            return
        }
        val first = !following
        following = true
        // The puck sits low on the screen, so the road ahead is visible.
        val height = mapView.height.toDouble()
        val top = (padding[1] + (height - padding[1] - padding[3]) * 0.45).coerceAtLeast(0.0)
        val position = CameraPosition.Builder()
            .target(puck.location.toLatLng())
            .zoom(FOLLOW_ZOOM)
            .tilt(FOLLOW_TILT)
            .bearing(if (puck.bearing >= 0) puck.bearing else map.cameraPosition.bearing)
            .padding(padding[0].toDouble(), top, padding[2].toDouble(), padding[3].toDouble())
            .build()
        // Linear over about one fix interval, so the camera glides between fixes.
        map.easeCamera(CameraUpdateFactory.newCameraPosition(position), if (first) FLY_MS else FOLLOW_MS, false)
    }

    private fun handleClick(map: MapLibreMap, latLng: LatLng): Boolean {
        val point = map.projection.toScreenLocation(latLng)
        val callbacks = callbacks()
        val markerId = idAt(map, point, MARKER_PINS, MARKER_RINGS)
        if (markerId != null) {
            callbacks.onMarkerClick?.invoke(markerId)
            return true
        }
        val routeId = idAt(map, point, ROUTE_CASING, ROUTE_LINE)
        if (routeId != null && callbacks.onRouteClick != null) {
            callbacks.onRouteClick.invoke(routeId)
            return true
        }
        callbacks.onMapClick?.invoke(latLng.toLatLon())
        return callbacks.onMapClick != null
    }

    private fun idAt(map: MapLibreMap, point: PointF, vararg layers: String): String? {
        val r = 14 * density
        val box = RectF(point.x - r, point.y - r, point.x + r, point.y + r)
        return map.queryRenderedFeatures(box, *layers).firstNotNullOfOrNull { it.getStringProperty("id") }
    }

    private fun source(id: String): GeoJsonSource? = style?.getSourceAs(id)

    private fun addAppLayers(style: Style) {
        style.addImage(MapImages.PIN, MapImages.pin(MapImages.MARKER_COLOR, density))
        style.addImage(MapImages.PIN_ACTIVE, MapImages.pin(MapImages.ACTIVE_MARKER_COLOR, density))
        style.addImage(MapImages.PUCK_ARROW, MapImages.puckArrow(density))
        style.addImage(MapImages.PUCK_DOT, MapImages.puckDot(density))
        val empty = FeatureCollection.fromFeatures(emptyList())
        style.addSource(GeoJsonSource(ROUTES, empty))
        style.addSource(GeoJsonSource(MARKERS, empty))
        style.addSource(GeoJsonSource(PUCK, empty))

        // Route lines under the first label layer, so street names stay readable, as in the web app.
        val active: Expression = toBool(get("active"))
        val casing = LineLayer(ROUTE_CASING, ROUTES).withProperties(
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            PropertyFactory.lineColor(switchCase(active, color(0xFF0B57D0.toInt()), color(0xFF8F9DB3.toInt()))),
            PropertyFactory.lineWidth(interpolate(linear(), zoom(), stop(8, 5), stop(12, 8), stop(16, 14))),
        )
        val line = LineLayer(ROUTE_LINE, ROUTES).withProperties(
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            PropertyFactory.lineColor(switchCase(active, color(0xFF1A73E8.toInt()), color(0xFFC5D2E6.toInt()))),
            PropertyFactory.lineWidth(interpolate(linear(), zoom(), stop(8, 3), stop(12, 5.5), stop(16, 10))),
        )
        val firstSymbol = style.layers.firstOrNull { it is SymbolLayer }?.id
        if (firstSymbol != null) {
            style.addLayerBelow(casing, firstSymbol)
            style.addLayerBelow(line, firstSymbol)
        } else {
            style.addLayer(casing)
            style.addLayer(line)
        }

        // Start and stops: rings, so they read differently from the destination pin.
        val isOrigin = eq(get("variant"), literal("origin"))
        style.addLayer(
            CircleLayer(MARKER_RINGS, MARKERS).withFilter(Expression.neq(get("variant"), literal("pin"))).withProperties(
                PropertyFactory.circleRadius(switchCase(isOrigin, literal(7f), literal(5f))),
                PropertyFactory.circleColor(color(0xFFFFFFFF.toInt())),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor(switchCase(isOrigin, color(0xFF1F1F1F.toInt()), color(0xFF5F6670.toInt()))),
            ),
        )
        style.addLayer(
            SymbolLayer(MARKER_PINS, MARKERS).withFilter(eq(get("variant"), literal("pin"))).withProperties(
                PropertyFactory.iconImage(switchCase(active, literal(MapImages.PIN_ACTIVE), literal(MapImages.PIN))),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
        style.addLayer(
            SymbolLayer(PUCK_LAYER, PUCK).withProperties(
                PropertyFactory.iconImage(get("image")),
                PropertyFactory.iconRotate(get("bearing")),
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
    }

    companion object {
        const val ROUTES = "app-routes"
        const val MARKERS = "app-markers"
        const val PUCK = "app-puck"
        const val ROUTE_CASING = "app-route-casing"
        const val ROUTE_LINE = "app-route-line"
        const val MARKER_RINGS = "app-marker-rings"
        const val MARKER_PINS = "app-marker-pins"
        const val PUCK_LAYER = "app-puck-layer"
        const val FLY_MS = 800
        const val FOLLOW_MS = 1_000
        const val FOLLOW_ZOOM = 17.0
        const val FOLLOW_TILT = 50.0
    }
}

private fun MapCamera.toCameraPosition(): CameraPosition =
    CameraPosition.Builder().target(center.toLatLng()).zoom(zoom).bearing(bearing).tilt(pitch).build()

private fun LatLon.toLatLng() = LatLng(lat, lon)

private fun LatLng.toLatLon() = LatLon(latitude, Geo.wrapLon(longitude))
