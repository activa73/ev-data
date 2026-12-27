package com.activa73.evdata.ui.trips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.activa73.evdata.domain.model.TripPoint
import kotlinx.coroutines.delay
import java.util.Locale
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point
import kotlin.math.cos

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val LEGACY_SOURCE_ID = "r5-route-source"
private const val LEGACY_LAYER_ID = "r5-route-layer"
private val ROUTE_COLORS = (
    MapStylePalette.SPEED_COLORS +
        MapStylePalette.ELEV_COLORS +
        listOf(
            MapStylePalette.CONSO_POSITIVE,
            MapStylePalette.CONSO_REGEN,
            MapStylePalette.CONSO_NEUTRAL,
        )
    ).distinct()
private const val SELECTED_SOURCE_ID = "r5-selected-point-source"
private const val SELECTED_LAYER_ID = "r5-selected-point-layer"

private fun routeSourceId(index: Int) = "r5-route-source-$index"
private fun routeLayerId(index: Int) = "r5-route-layer-$index"

@Composable
fun RouteMap(
    points: List<TripPoint>,
    mode: MapMode,
    selectedIndex: Int?,
    onPointSelected: (Int) -> Unit,
    onTouchActiveChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var fitted by remember(mapInstance) { mutableStateOf(false) }
    val currentOnSelected by rememberUpdatedState(onPointSelected)
    val currentOnTouchActive by rememberUpdatedState(onTouchActiveChanged)
    val currentPoints by rememberUpdatedState(points)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        when {
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> {
                mapView.onStart()
                mapView.onResume()
            }
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ->
                mapView.onStart()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    LaunchedEffect(points, mode, loadedStyle) {
        val style = loadedStyle ?: return@LaunchedEffect
        renderRoute(style, points, mode)
        updateSelectedPoint(style, points, currentSelectedIndex)
    }

    LaunchedEffect(selectedIndex, loadedStyle, points) {
        val style = loadedStyle ?: return@LaunchedEffect
        updateSelectedPoint(style, points, selectedIndex)
    }

    LaunchedEffect(points, mapInstance) {
        val map = mapInstance ?: return@LaunchedEffect
        if (fitted || points.isEmpty()) return@LaunchedEffect
        repeat(30) {
            if (map.width > 0 && map.height > 0) {
                val moved = runCatching {
                    if (points.size == 1) {
                        val point = points.first()
                        map.moveCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(point.latitude, point.longitude),
                                16.0,
                            ),
                        )
                    } else {
                        val builder = LatLngBounds.Builder()
                        points.forEach { builder.include(LatLng(it.latitude, it.longitude)) }
                        map.moveCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 80))
                    }
                }.isSuccess
                if (moved) {
                    fitted = true
                    return@LaunchedEffect
                }
            }
            delay(100)
        }
    }

    LaunchedEffect(selectedIndex, mapInstance, points) {
        val map = mapInstance
        val index = selectedIndex
        if (map != null && index != null && index in points.indices) {
            val point = points[index]
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(point.latitude, point.longitude), 15.0),
                400,
            )
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = {
                mapView.apply {
                    setOnTouchListener { _, event ->
                        when (event.actionMasked) {
                            android.view.MotionEvent.ACTION_DOWN -> currentOnTouchActive(true)
                            android.view.MotionEvent.ACTION_UP,
                            android.view.MotionEvent.ACTION_CANCEL,
                            -> currentOnTouchActive(false)
                        }
                        false
                    }
                    getMapAsync { map ->
                        mapInstance = map
                        map.setStyle(Style.Builder().fromUri(STYLE_URL)) { style ->
                            loadedStyle = style
                            renderRoute(style, currentPoints, mode)
                            map.addOnMapClickListener { latLng ->
                                val index = nearestPointIndex(currentPoints, latLng)
                                if (index >= 0) {
                                    currentOnSelected(index)
                                    true
                                } else {
                                    false
                                }
                            }
                        }
                    }
                }
            },
        )
        MapGradientLegend(
            points = points,
            mode = mode,
            modifier = Modifier.align(Alignment.TopStart),
        )
        Text(
            text = "© OpenStreetMap contributors",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .background(Color.White.copy(alpha = 0.7f))
                .padding(horizontal = 3.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Color.Black,
        )
    }
}

private data class MapGradientLegendData(
    val title: String,
    val colors: List<Color>,
    val minLabel: String,
    val maxLabel: String,
)

@Composable
private fun MapGradientLegend(
    points: List<TripPoint>,
    mode: MapMode,
    modifier: Modifier = Modifier,
) {
    val legend = remember(points, mode) { buildMapGradientLegend(points, mode) } ?: return
    Column(
        modifier = modifier
            .padding(6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = legend.title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(modifier = Modifier.width(128.dp).height(8.dp)) {
            drawRoundRect(
                brush = Brush.horizontalGradient(legend.colors),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
        }
        Row(
            modifier = Modifier.width(128.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = legend.minLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = legend.maxLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun buildMapGradientLegend(
    points: List<TripPoint>,
    mode: MapMode,
): MapGradientLegendData? {
    if (points.isEmpty()) return null
    return when (mode) {
        MapMode.VITESSE -> {
            val speeds = points.map { it.speedKmh }.filter { it.isFinite() }
            if (speeds.isEmpty()) return null
            val minSpeed = speeds.minOrNull() ?: 0.0
            val maxSpeed = speeds.maxOrNull() ?: 0.0
            MapGradientLegendData(
                title = "Vitesse",
                colors = MapStylePalette.SPEED_COLORS.map(::parseMapColor),
                minLabel = String.format(Locale.FRENCH, "%.0f km/h", minSpeed),
                maxLabel = String.format(Locale.FRENCH, "%.0f km/h", maxSpeed),
            )
        }
        MapMode.DENIVELE -> {
            val altitudes = points.mapNotNull { it.altitudeMeters }.filter { it.isFinite() }
            if (altitudes.isEmpty()) return null
            val minAltitude = altitudes.minOrNull() ?: 0.0
            val maxAltitude = altitudes.maxOrNull() ?: 0.0
            MapGradientLegendData(
                title = "Altitude",
                colors = MapStylePalette.ELEV_COLORS.map(::parseMapColor),
                minLabel = String.format(Locale.FRENCH, "%.0f m", minAltitude),
                maxLabel = String.format(Locale.FRENCH, "%.0f m", maxAltitude),
            )
        }
        MapMode.CONSO -> null
    }
}

private fun parseMapColor(hex: String): Color =
    Color(("FF" + hex.removePrefix("#")).toLong(16))

private fun renderRoute(style: Style, points: List<TripPoint>, mode: MapMode) {
    style.getLayer(LEGACY_LAYER_ID)?.let { style.removeLayer(it) }
    style.getSource(LEGACY_SOURCE_ID)?.let { style.removeSource(it) }
    ROUTE_COLORS.indices.forEach { index ->
        style.getLayer(routeLayerId(index))?.let { style.removeLayer(it) }
        style.getSource(routeSourceId(index))?.let { style.removeSource(it) }
    }
    if (points.size < 2) {
        ensureSelectedPointLayer(style)
        return
    }

    val altitudes = points.mapNotNull { it.altitudeMeters }
    val minAlt = altitudes.minOrNull() ?: 0.0
    val maxAlt = altitudes.maxOrNull() ?: 0.0
    val speeds = points.map { it.speedKmh }.filter { it.isFinite() }
    val minSpeed = speeds.minOrNull() ?: 0.0
    val maxSpeed = speeds.maxOrNull() ?: 0.0

    val runsByColor = linkedMapOf<String, MutableList<LineString>>()
    var currentColor: String? = null
    var currentPoints = mutableListOf<Point>()
    fun flushRun() {
        val color = currentColor ?: return
        if (currentPoints.size >= 2) {
            runsByColor.getOrPut(color) { mutableListOf() }
                .add(LineString.fromLngLats(currentPoints.toList()))
        }
        currentPoints = mutableListOf()
    }
    points.zipWithNext().forEach { (start, end) ->
        val color = MapStylePalette.segmentColor(
            start = start,
            end = end,
            mode = mode,
            minAltitude = minAlt,
            maxAltitude = maxAlt,
            minSpeedKmh = minSpeed,
            maxSpeedKmh = maxSpeed,
        )
        if (color != currentColor) {
            flushRun()
            currentColor = color
            currentPoints.add(Point.fromLngLat(start.longitude, start.latitude))
        }
        currentPoints.add(Point.fromLngLat(end.longitude, end.latitude))
    }
    flushRun()

    val featuresByColor = runsByColor.mapValues { (_, runs) ->
        Feature.fromGeometry(MultiLineString.fromLineStrings(runs))
    }

    featuresByColor.forEach { (color, feature) ->
        val index = ROUTE_COLORS.indexOf(color)
        if (index < 0) return@forEach
        style.addSource(
            GeoJsonSource(
                routeSourceId(index),
                FeatureCollection.fromFeatures(listOf(feature)),
            ),
        )
        val layer = LineLayer(routeLayerId(index), routeSourceId(index)).withProperties(
            PropertyFactory.lineColor(color),
            PropertyFactory.lineWidth(5f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
        addLayerOnTop(style, layer)
    }
    addEndpointMarkers(style, points.first(), points.last())
    ensureSelectedPointLayer(style)
}

private fun addLayerOnTop(style: Style, layer: org.maplibre.android.style.layers.Layer) {
    val topLayerId = style.layers.lastOrNull()?.id
    if (topLayerId != null) {
        style.addLayerAbove(layer, topLayerId)
    } else {
        style.addLayer(layer)
    }
}

private fun addEndpointMarkers(style: Style, start: TripPoint, end: TripPoint) {
    addEndpointMarker(
        style = style,
        sourceId = "r5-start-marker-source",
        layerId = "r5-start-marker-layer",
        point = start,
        color = "#2E9E4F",
    )
    addEndpointMarker(
        style = style,
        sourceId = "r5-end-marker-source",
        layerId = "r5-end-marker-layer",
        point = end,
        color = "#C62828",
    )
}

private fun addEndpointMarker(
    style: Style,
    sourceId: String,
    layerId: String,
    point: TripPoint,
    color: String,
) {
    style.getLayer(layerId)?.let { style.removeLayer(it) }
    style.getSource(sourceId)?.let { style.removeSource(it) }
    style.addSource(
        GeoJsonSource(
            sourceId,
            FeatureCollection.fromFeatures(
                listOf(
                    Feature.fromGeometry(
                        Point.fromLngLat(point.longitude, point.latitude),
                    ),
                ),
            ),
        ),
    )
    addLayerOnTop(
        style,
        CircleLayer(layerId, sourceId).withProperties(
            PropertyFactory.circleColor(color),
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(2f),
        ),
    )
}

private fun ensureSelectedPointLayer(style: Style) {
    style.getLayer(SELECTED_LAYER_ID)?.let { style.removeLayer(it) }
    if (style.getSource(SELECTED_SOURCE_ID) == null) {
        style.addSource(
            GeoJsonSource(
                SELECTED_SOURCE_ID,
                FeatureCollection.fromFeatures(emptyList<Feature>()),
            ),
        )
    }
    val layer = CircleLayer(SELECTED_LAYER_ID, SELECTED_SOURCE_ID).withProperties(
        PropertyFactory.circleColor("#C62828"),
        PropertyFactory.circleRadius(7f),
        PropertyFactory.circleStrokeColor("#FFFFFF"),
        PropertyFactory.circleStrokeWidth(2f),
    )
    addLayerOnTop(style, layer)
}

private fun updateSelectedPoint(
    style: Style,
    points: List<TripPoint>,
    selectedIndex: Int?,
) {
    val source = style.getSource(SELECTED_SOURCE_ID) as? GeoJsonSource ?: return
    val features = if (selectedIndex != null && selectedIndex in points.indices) {
        val point = points[selectedIndex]
        listOf(
            Feature.fromGeometry(
                Point.fromLngLat(point.longitude, point.latitude),
            ),
        )
    } else {
        emptyList()
    }
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun nearestPointIndex(points: List<TripPoint>, latLng: LatLng): Int {
    if (points.isEmpty()) return -1
    var bestIndex = -1
    var bestDistance = Double.MAX_VALUE
    points.forEachIndexed { index, point ->
        val dLat = point.latitude - latLng.latitude
        val dLng = (point.longitude - latLng.longitude) * cos(Math.toRadians(latLng.latitude))
        val distance = dLat * dLat + dLng * dLng
        if (distance < bestDistance) {
            bestDistance = distance
            bestIndex = index
        }
    }
    return bestIndex
}
