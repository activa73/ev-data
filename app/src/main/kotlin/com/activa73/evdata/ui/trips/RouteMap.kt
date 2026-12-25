package com.activa73.evdata.ui.trips

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.model.TripPoint
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.cos

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val SOURCE_ID = "r5-route-source"
private const val LAYER_ID = "r5-route-layer"
private const val SELECTED_SOURCE_ID = "r5-selected-point-source"
private const val SELECTED_LAYER_ID = "r5-selected-point-layer"

@Composable
fun RouteMap(
    points: List<TripPoint>,
    mode: MapMode,
    selectedIndex: Int?,
    onPointSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var fitted by remember { mutableStateOf(false) }
    val currentOnSelected by rememberUpdatedState(onPointSelected)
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

    LaunchedEffect(points, mode, mapInstance) {
        val map = mapInstance ?: return@LaunchedEffect
        if (!fitted && points.size >= 2) {
            val builder = LatLngBounds.Builder()
            points.forEach { builder.include(LatLng(it.latitude, it.longitude)) }
            runCatching {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 100), 600)
            }
            fitted = true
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

private fun renderRoute(style: Style, points: List<TripPoint>, mode: MapMode) {
    style.getLayer(LAYER_ID)?.let { style.removeLayer(it) }
    style.getSource(SOURCE_ID)?.let { style.removeSource(it) }
    if (points.size < 2) {
        ensureSelectedPointLayer(style)
        return
    }

    val altitudes = points.mapNotNull { it.altitudeMeters }
    val minAlt = altitudes.minOrNull() ?: 0.0
    val maxAlt = altitudes.maxOrNull() ?: 0.0

    val features = points.zipWithNext().map { (start, end) ->
        val color = MapStylePalette.segmentColor(start, end, mode, minAlt, maxAlt)
        Feature.fromGeometry(
            LineString.fromLngLats(
                listOf(
                    Point.fromLngLat(start.longitude, start.latitude),
                    Point.fromLngLat(end.longitude, end.latitude),
                ),
            ),
        ).apply { addStringProperty("color", color) }
    }

    style.addSource(GeoJsonSource(SOURCE_ID, FeatureCollection.fromFeatures(features)))
    val layer = LineLayer(LAYER_ID, SOURCE_ID).withProperties(
        PropertyFactory.lineColor(Expression.get("color")),
        PropertyFactory.lineWidth(5f),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )
    style.addLayer(layer)
    ensureSelectedPointLayer(style)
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
    style.addLayer(layer)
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
