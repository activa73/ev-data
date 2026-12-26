package com.activa73.evdata.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.util.Locale

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val HOME_SOURCE_ID = "ev-home-picker-source"
private const val HOME_LAYER_ID = "ev-home-picker-layer"

@Composable
internal fun HomeLocationMapPickerDialog(
    initialLatitude: Double?,
    initialLongitude: Double?,
    onDismiss: () -> Unit,
    onConfirm: (Double, Double) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }
    var selected by remember {
        mutableStateOf(
            if (initialLatitude != null && initialLongitude != null) {
                LatLng(initialLatitude, initialLongitude)
            } else {
                null
            },
        )
    }
    var markerSource by remember { mutableStateOf<GeoJsonSource?>(null) }
    var styleLoaded by remember { mutableStateOf(false) }
    val currentSelected by rememberUpdatedState(selected)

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

    LaunchedEffect(selected, markerSource) {
        updateMarker(markerSource, selected)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Choisir le domicile sur la carte", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Touchez la carte pour placer le domicile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(280.dp),
                        factory = {
                            mapView.apply {
                                getMapAsync { map: MapLibreMap ->
                                    val start = currentSelected ?: LatLng(46.6, 2.3)
                                    val zoom = if (currentSelected != null) 13.0 else 5.0
                                    map.moveCamera(CameraUpdateFactory.newLatLngZoom(start, zoom))
                                    map.addOnMapClickListener { latLng ->
                                        selected = latLng
                                        updateMarker(markerSource, latLng)
                                        true
                                    }
                                    map.setStyle(Style.Builder().fromUri(STYLE_URL)) { style ->
                                        val source = GeoJsonSource(
                                            HOME_SOURCE_ID,
                                            FeatureCollection.fromFeatures(emptyList<Feature>()),
                                        )
                                        style.addSource(source)
                                        style.addLayer(
                                            CircleLayer(HOME_LAYER_ID, HOME_SOURCE_ID).withProperties(
                                                PropertyFactory.circleColor("#C62828"),
                                                PropertyFactory.circleRadius(9f),
                                                PropertyFactory.circleStrokeColor("#FFFFFF"),
                                                PropertyFactory.circleStrokeWidth(2f),
                                            ),
                                        )
                                        markerSource = source
                                        updateMarker(source, currentSelected)
                                        styleLoaded = true
                                    }
                                }
                            }
                        },
                    )
                }
                selected?.let { point ->
                    Text(
                        text = "Point : %.5f, %.5f".format(
                            Locale.FRENCH,
                            point.latitude,
                            point.longitude,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Annuler") }
                    Button(
                        onClick = {
                            selected?.let { point -> onConfirm(point.latitude, point.longitude) }
                        },
                        enabled = selected != null,
                    ) {
                        Text("Utiliser ce point")
                    }
                }
            }
        }
    }
}

private fun updateMarker(source: GeoJsonSource?, point: LatLng?) {
    if (source == null) return
    source.setGeoJson(
        if (point == null) {
            FeatureCollection.fromFeatures(emptyList<Feature>())
        } else {
            FeatureCollection.fromFeatures(
                listOf(
                    Feature.fromGeometry(
                        Point.fromLngLat(point.longitude, point.latitude),
                    ),
                ),
            )
        },
    )
}
