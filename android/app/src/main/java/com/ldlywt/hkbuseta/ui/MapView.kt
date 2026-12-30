package com.ldlywt.hkbuseta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ldlywt.hkbuseta.R
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * Real MapLibre map (same engine as the web version).
 *
 * The web version serves its own PMTiles from pmtiles.hkbus.app; that
 * archive is the original project's tile server, so Android uses the
 * public OpenFreeMap vector style (OpenStreetMap data) instead of
 * hot-linking their tiles. Attribution is shown on the map.
 */
private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val DARK_MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"

data class MapPoint(val lat: Double, val lng: Double, val highlighted: Boolean = false)

/**
 * Map with stop markers and an optional route polyline.
 * [points] are drawn as circles (highlighted = accent, larger);
 * when [drawLine] is true they are also connected in order.
 * Camera fits all points, or centres on the first point.
 */
@Composable
fun HkMap(
    points: List<MapPoint>,
    modifier: Modifier = Modifier,
    drawLine: Boolean = false,
    centerLat: Double? = null,
    centerLng: Double? = null,
    zoom: Double = 15.0,
) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accentArgb = palette.accent.toArgb()
    val dark = palette.dark

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context)
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(null)
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card),
    ) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
        ) { view ->
            view.getMapAsync { map ->
                map.uiSettings.isAttributionEnabled = false
                map.uiSettings.isLogoEnabled = false
                map.uiSettings.isCompassEnabled = true
                val styleUrl = if (dark) DARK_MAP_STYLE_URL else MAP_STYLE_URL
                map.setStyle(Style.Builder().fromUri(styleUrl)) { style ->
                    addMapLayers(style, points, drawLine, accentArgb)
                    moveCamera(map, points, centerLat, centerLng, zoom)
                }
            }
        }
        Text(
            stringResource(R.string.map_attribution),
            color = palette.sub,
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .background(Color.White.copy(alpha = 0.75f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun addMapLayers(
    style: Style,
    points: List<MapPoint>,
    drawLine: Boolean,
    accentArgb: Int,
) {
    if (points.isEmpty()) return
    if (drawLine && points.size > 1) {
        val line = LineString.fromLngLats(
            points.map { Point.fromLngLat(it.lng, it.lat) },
        )
        style.addSource(
            GeoJsonSource(
                "route-line",
                FeatureCollection.fromFeature(Feature.fromGeometry(line)),
            ),
        )
        style.addLayer(
            LineLayer("route-line-layer", "route-line").withProperties(
                PropertyFactory.lineColor(accentArgb),
                PropertyFactory.lineWidth(3.5f),
                PropertyFactory.lineOpacity(0.85f),
            ),
        )
    }
    val features = points.map { point ->
        Feature.fromGeometry(Point.fromLngLat(point.lng, point.lat)).apply {
            addBooleanProperty("highlighted", point.highlighted)
        }
    }
    style.addSource(
        GeoJsonSource("stops", FeatureCollection.fromFeatures(features)),
    )
    style.addLayer(
        CircleLayer("stops-layer", "stops").withProperties(
            PropertyFactory.circleRadius(
                org.maplibre.android.style.expressions.Expression.switchCase(
                    org.maplibre.android.style.expressions.Expression.get("highlighted"),
                    org.maplibre.android.style.expressions.Expression.literal(7f),
                    org.maplibre.android.style.expressions.Expression.literal(4.5f),
                ),
            ),
            PropertyFactory.circleColor(accentArgb),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
            PropertyFactory.circleStrokeWidth(1.5f),
        ),
    )
}

private fun moveCamera(
    map: MapLibreMap,
    points: List<MapPoint>,
    centerLat: Double?,
    centerLng: Double?,
    zoom: Double,
) {
    when {
        centerLat != null && centerLng != null -> {
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(centerLat, centerLng))
                .zoom(zoom)
                .build()
        }
        points.size > 1 -> {
            val bounds = LatLngBounds.Builder()
            points.forEach { bounds.include(LatLng(it.lat, it.lng)) }
            runCatching {
                map.moveCamera(
                    CameraUpdateFactory.newLatLngBounds(bounds.build(), 48),
                )
            }.onFailure {
                val first = points.first()
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(first.lat, first.lng))
                    .zoom(13.0)
                    .build()
            }
        }
        points.size == 1 -> {
            val point = points.first()
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(point.lat, point.lng))
                .zoom(zoom)
                .build()
        }
        else -> {
            // Hong Kong overview.
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(22.32, 114.17))
                .zoom(10.5)
                .build()
        }
    }
}
