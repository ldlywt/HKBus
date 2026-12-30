package com.ldlywt.hkbuseta.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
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
import org.maplibre.android.maps.MapLibreMapOptions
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
import kotlinx.coroutines.delay
import kotlin.math.hypot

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
 *
 * The style is loaded once (again only when the dark-mode style
 * changes); later [points] updates only swap the GeoJSON sources, and
 * the camera only refits when the point coordinates themselves change
 * — a highlight-only change must not yank the camera around.
 * [onPointClick] receives the index of the nearest marker when the
 * user taps close to one. A style/tile load failure shows a quiet
 * placeholder instead of a blank box.
 */
@Composable
fun HkMap(
    points: List<MapPoint>,
    modifier: Modifier = Modifier,
    drawLine: Boolean = false,
    centerLat: Double? = null,
    centerLng: Double? = null,
    zoom: Double = 15.0,
    height: Dp = 240.dp,
    onPointClick: ((Int) -> Unit)? = null,
) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accentArgb = palette.accent.toArgb()
    val dark = palette.dark

    val cardArgb = palette.card.toArgb()
    val mapView = remember {
        MapLibre.getInstance(context)
        // Texture mode (TextureView) instead of the default SurfaceView:
        // a SurfaceView punches a hole in the window and ignores Compose
        // alpha/clip/transition animations, so entering a map page
        // flashed black/white for a frame while the rest of the page
        // slid/faded in. A TextureView composites inside the view
        // hierarchy like any other view (and feeds the Haze glass nav
        // blur correctly), at a small rendering cost that is fine for
        // these card-sized maps.
        MapView(
            context,
            MapLibreMapOptions.createFromAttributes(context).textureMode(true),
        ).apply { setBackgroundColor(cardArgb) }
    }
    // Keep the not-yet-rendered map area the same colour as the card
    // around it (theme/accent changes included) so it never flashes a
    // contrasting blank.
    var appliedBgArgb by remember { mutableStateOf(cardArgb) }
    SideEffect {
        if (appliedBgArgb != cardArgb) {
            appliedBgArgb = cardArgb
            mapView.setBackgroundColor(cardArgb)
        }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    // True once a frame has actually rendered with the current style;
    // until then an opaque same-colour placeholder covers the map.
    var mapVisible by remember { mutableStateOf(false) }
    // Coordinate identity (highlight excluded) of the last camera fit.
    var cameraKey by remember { mutableStateOf<String?>(null) }

    val latestPoints by rememberUpdatedState(points)
    val latestOnPointClick by rememberUpdatedState(onPointClick)
    val latestCenterLat by rememberUpdatedState(centerLat)
    val latestCenterLng by rememberUpdatedState(centerLng)
    val latestZoom by rememberUpdatedState(zoom)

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

    var listenersAdded by remember { mutableStateOf(false) }

    // Load (or reload for dark mode) the style once per style URL.
    LaunchedEffect(mapView, dark) {
        mapView.getMapAsync { readyMap ->
            map = readyMap
            readyMap.uiSettings.isAttributionEnabled = false
            readyMap.uiSettings.isLogoEnabled = false
            readyMap.uiSettings.isCompassEnabled = true
            val firstLoad = !listenersAdded
            if (firstLoad) {
                listenersAdded = true
                mapView.addOnDidFailLoadingMapListener { loadFailed = true }
                // Reveal the map only after a frame has rendered with
                // the loaded style; before that the placeholder covers
                // the blank GL surface.
                mapView.addOnDidFinishRenderingFrameListener { _, _, _ ->
                    if (styleReady && !mapVisible) mapVisible = true
                }
            }
            // Pre-position the camera before the style loads so the
            // first rendered frame is already at the right place
            // instead of flashing the default world view.
            moveCamera(
                readyMap, latestPoints, latestCenterLat, latestCenterLng,
                latestZoom,
            )
            if (firstLoad) readyMap.addOnMapClickListener { latLng ->
                val callback = latestOnPointClick ?: return@addOnMapClickListener false
                val current = latestPoints
                if (current.isEmpty()) return@addOnMapClickListener false
                val tap = readyMap.projection.toScreenLocation(latLng)
                var bestIndex = -1
                var bestDistance = Double.MAX_VALUE
                current.forEachIndexed { index, point ->
                    val screen = readyMap.projection
                        .toScreenLocation(LatLng(point.lat, point.lng))
                    val distance = hypot(
                        (screen.x - tap.x).toDouble(),
                        (screen.y - tap.y).toDouble(),
                    )
                    if (distance < bestDistance) {
                        bestDistance = distance
                        bestIndex = index
                    }
                }
                // ~48dp tap target at typical densities.
                if (bestIndex >= 0 && bestDistance <= 144.0) {
                    callback(bestIndex)
                    true
                } else {
                    false
                }
            }
            val styleUrl = if (dark) DARK_MAP_STYLE_URL else MAP_STYLE_URL
            styleReady = false
            mapVisible = false
            readyMap.setStyle(Style.Builder().fromUri(styleUrl)) {
                loadFailed = false
                styleReady = true
                cameraKey = null // refit after a style reload
            }
        }
    }

    // Swap marker/line sources when points change; refit the camera
    // only when the coordinates (or explicit centre) change.
    LaunchedEffect(map, styleReady, points, drawLine, accentArgb, centerLat, centerLng) {
        val readyMap = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val style = readyMap.style ?: return@LaunchedEffect
        addMapLayers(style, points, drawLine, accentArgb)
        val key = buildString {
            append(centerLat).append(',').append(centerLng).append('|')
            points.forEach { append(it.lat).append(',').append(it.lng).append(';') }
        }
        if (key != cameraKey) {
            cameraKey = key
            moveCamera(readyMap, points, centerLat, centerLng, zoom)
        }
    }

    // Fallback: if the frame listener never fires (e.g. tiles stall),
    // reveal whatever has rendered shortly after the style loads
    // rather than leaving the placeholder up.
    LaunchedEffect(styleReady) {
        if (styleReady && !mapVisible) {
            delay(1200)
            mapVisible = true
        }
    }
    val placeholderAlpha by animateFloatAsState(
        targetValue = if (mapVisible || loadFailed) 0f else 1f,
        animationSpec = tween(250),
        label = "mapPlaceholder",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card),
    ) {
        AndroidView(
            // The remembered MapView instance is reused for the whole
            // life of this composable; update is a deliberate no-op so
            // recompositions (height animation, highlight changes)
            // never recreate the GL surface.
            factory = { mapView },
            update = { },
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
        )
        if (placeholderAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .alpha(placeholderAlpha)
                    .background(palette.card),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Pin,
                    contentDescription = null,
                    tint = palette.line,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        if (loadFailed) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.bg),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        AppIcons.Pin,
                        contentDescription = null,
                        tint = palette.sub,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        stringResource(R.string.detail_map_unavailable),
                        color = palette.sub,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        if (mapVisible && !loadFailed) Text(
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
    // Replace previous layers/sources so highlight updates are cheap
    // and never stack duplicates.
    runCatching { style.removeLayer("route-line-layer") }
    runCatching { style.removeLayer("stops-layer") }
    runCatching { style.removeSource("route-line") }
    runCatching { style.removeSource("stops") }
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
