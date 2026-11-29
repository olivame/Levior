package app.levior.map.maplibre

import android.graphics.Color
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.levior.core.map.MapCameraTarget
import app.levior.core.map.MapCanvasRenderer
import app.levior.core.map.MapStyleConfig
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Open-source BSD-2-Clause MapLibre Native 13.x renderer.
 * Always keeps a stable TextureView GL surface so toggling frosted glass never causes a white screen,
 * and uses intentional long-press (with haptic feedback) for pin picking to eliminate accidental taps.
 */
@Singleton
class MapLibreCanvasRenderer @Inject constructor() : MapCanvasRenderer {

    @Composable
    override fun RenderMap(
        modifier: Modifier,
        styleConfig: MapStyleConfig,
        useTextureMode: Boolean,
        cameraTarget: MapCameraTarget,
        selectedPoint: GeoPoint,
        previewPoint: GeoPoint?,
        activeMockPoint: GeoPoint?,
        routePoints: List<GeoPoint>,
        routeStopPoints: List<GeoPoint>,
        isMockRunning: Boolean,
        onMapTap: () -> Unit,
        onMapLongPress: (GeoPoint) -> Unit,
        onCameraIdle: (GeoPoint, Double) -> Unit,
    ) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val resolvedStyle = remember(styleConfig) { MapStyleBuilder.resolve(styleConfig) }
        val latestTileSystem by rememberUpdatedState(resolvedStyle.tileSystem)
        val latestOnMapTap by rememberUpdatedState(onMapTap)
        val latestOnMapLongPress by rememberUpdatedState(onMapLongPress)
        val latestOnCameraIdle by rememberUpdatedState(onCameraIdle)

        remember(context) {
            MapLibre.getInstance(context.applicationContext)
        }

        val mapView = remember(context, useTextureMode) {
            val options = MapLibreMapOptions.createFromAttributes(context)
                .textureMode(useTextureMode)
                .compassEnabled(false)
                .logoEnabled(false)
                .attributionEnabled(false)
            MapView(context, options).apply {
                onCreate(Bundle())
            }
        }

        var mapInstance by remember(mapView) { mutableStateOf<MapLibreMap?>(null) }
        var loadedStyleKey by remember(mapView) { mutableStateOf<String?>(null) }
        var previousTileSystem by remember(mapView) { mutableStateOf<CoordinateSystem?>(null) }

        DisposableEffect(lifecycleOwner, mapView) {
            // Sync initial lifecycle state immediately if Activity is already STARTED/RESUMED
            val initialState = lifecycleOwner.lifecycle.currentState
            if (initialState.isAtLeast(Lifecycle.State.STARTED)) {
                runCatching { mapView.onStart() }
            }
            if (initialState.isAtLeast(Lifecycle.State.RESUMED)) {
                runCatching { mapView.onResume() }
            }

            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> runCatching { mapView.onStart() }
                    Lifecycle.Event.ON_RESUME -> runCatching { mapView.onResume() }
                    Lifecycle.Event.ON_PAUSE -> runCatching { mapView.onPause() }
                    Lifecycle.Event.ON_STOP -> runCatching { mapView.onStop() }
                    Lifecycle.Event.ON_DESTROY -> runCatching { mapView.onDestroy() }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                runCatching { mapView.onPause() }
                runCatching { mapView.onStop() }
                runCatching { mapView.onDestroy() }
            }
        }

        LaunchedEffect(mapInstance, resolvedStyle.cacheKey) {
            val map = mapInstance ?: return@LaunchedEffect
            if (loadedStyleKey != resolvedStyle.cacheKey) {
                val oldSystem = previousTileSystem
                val newSystem = resolvedStyle.tileSystem
                loadedStyleKey = resolvedStyle.cacheKey
                previousTileSystem = newSystem

                if (oldSystem != null && oldSystem != newSystem) {
                    map.cameraPosition.target?.let { cur ->
                        val canonical = GeoPoint(cur.latitude, cur.longitude, oldSystem).toWgs84()
                        val shifted = canonical.toSystem(newSystem)
                        map.moveCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(shifted.latitude, shifted.longitude))
                                    .zoom(map.cameraPosition.zoom)
                                    .build()
                            )
                        )
                    }
                }

                val builder = when (resolvedStyle) {
                    is ResolvedMapStyle.InlineJson -> Style.Builder().fromJson(resolvedStyle.json)
                    is ResolvedMapStyle.RemoteUri -> Style.Builder().fromUri(resolvedStyle.uri)
                }
                map.setStyle(builder) { style ->
                    ensureLeviorLayers(style)
                    updateMarkerSources(style, selectedPoint, previewPoint, activeMockPoint, routePoints, routeStopPoints, isMockRunning, newSystem)
                }
            }
        }

        LaunchedEffect(mapInstance, selectedPoint, previewPoint, activeMockPoint, routePoints, routeStopPoints, isMockRunning, resolvedStyle.tileSystem) {
            val style = mapInstance?.style ?: return@LaunchedEffect
            if (style.isFullyLoaded) {
                ensureLeviorLayers(style)
                updateMarkerSources(style, selectedPoint, previewPoint, activeMockPoint, routePoints, routeStopPoints, isMockRunning, resolvedStyle.tileSystem)
            }
        }

        LaunchedEffect(mapInstance, cameraTarget.requestId) {
            val map = mapInstance ?: return@LaunchedEffect
            val projected = cameraTarget.center.toSystem(resolvedStyle.tileSystem)
            val position = CameraPosition.Builder()
                .target(LatLng(projected.latitude, projected.longitude))
                .zoom(cameraTarget.zoom)
                .build()
            val update = CameraUpdateFactory.newCameraPosition(position)
            if (cameraTarget.animate) {
                map.animateCamera(update, 420)
            } else {
                map.moveCamera(update)
            }
        }

        key(mapView) {
            AndroidView(
                modifier = modifier,
                factory = {
                    mapView.apply {
                        getMapAsync { map ->
                            mapInstance = map
                            map.uiSettings.isRotateGesturesEnabled = true
                            map.uiSettings.isTiltGesturesEnabled = false
                            val initProjected = cameraTarget.center.toSystem(latestTileSystem)
                            map.moveCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    CameraPosition.Builder()
                                        .target(LatLng(initProjected.latitude, initProjected.longitude))
                                        .zoom(cameraTarget.zoom)
                                        .build()
                                )
                            )
                            // Single tap only dismisses overlays — never accidentally moves pin!
                            map.addOnMapClickListener {
                                latestOnMapTap()
                                true
                            }
                            // Intentional long-press (~400ms) drops anchor with crisp haptic feedback
                            map.addOnMapLongClickListener { latLng ->
                                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                val canonicalWgs = GeoPoint(
                                    latitude = latLng.latitude,
                                    longitude = latLng.longitude,
                                    system = latestTileSystem,
                                ).toWgs84()
                                latestOnMapLongPress(canonicalWgs)
                                true
                            }
                            map.addOnCameraIdleListener {
                                val target = map.cameraPosition.target ?: return@addOnCameraIdleListener
                                val canonicalWgs = GeoPoint(
                                    latitude = target.latitude,
                                    longitude = target.longitude,
                                    system = latestTileSystem,
                                ).toWgs84()
                                latestOnCameraIdle(canonicalWgs, map.cameraPosition.zoom)
                            }
                        }
                    }
                },
            )
        }
    }

    private fun ensureLeviorLayers(style: Style) {
        if (style.getSource(SRC_ROUTE) == null) {
            style.addSource(GeoJsonSource(SRC_ROUTE))
        }
        if (style.getSource(SRC_ROUTE_START) == null) {
            style.addSource(GeoJsonSource(SRC_ROUTE_START))
        }
        if (style.getSource(SRC_ROUTE_END) == null) {
            style.addSource(GeoJsonSource(SRC_ROUTE_END))
        }
        if (style.getSource(SRC_ROUTE_STOPS) == null) {
            style.addSource(GeoJsonSource(SRC_ROUTE_STOPS))
        }
        if (style.getSource(SRC_SELECTED) == null) {
            style.addSource(GeoJsonSource(SRC_SELECTED))
        }
        if (style.getSource(SRC_ACTIVE) == null) {
            style.addSource(GeoJsonSource(SRC_ACTIVE))
        }
        if (style.getSource(SRC_PREVIEW) == null) {
            style.addSource(GeoJsonSource(SRC_PREVIEW))
        }
        if (style.getLayer(LAYER_ROUTE_CASING) == null) {
            style.addLayer(
                LineLayer(LAYER_ROUTE_CASING, SRC_ROUTE).withProperties(
                    lineColor(Color.WHITE),
                    lineWidth(7.0f),
                    lineOpacity(0.85f),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                )
            )
        }
        if (style.getLayer(LAYER_ROUTE_LINE) == null) {
            style.addLayer(
                LineLayer(LAYER_ROUTE_LINE, SRC_ROUTE).withProperties(
                    lineColor(Color.parseColor("#007AFF")),
                    lineWidth(4.2f),
                    lineOpacity(0.95f),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                )
            )
        }
        if (style.getLayer(LAYER_ROUTE_START) == null) {
            style.addLayer(
                CircleLayer(LAYER_ROUTE_START, SRC_ROUTE_START).withProperties(
                    circleRadius(6.0f),
                    circleColor(Color.parseColor("#16A34A")),
                    circleStrokeColor(Color.WHITE),
                    circleStrokeWidth(2.4f),
                )
            )
        }
        if (style.getLayer(LAYER_ROUTE_END) == null) {
            style.addLayer(
                CircleLayer(LAYER_ROUTE_END, SRC_ROUTE_END).withProperties(
                    circleRadius(6.0f),
                    circleColor(Color.parseColor("#DC2626")),
                    circleStrokeColor(Color.WHITE),
                    circleStrokeWidth(2.4f),
                )
            )
        }
        if (style.getLayer(LAYER_ROUTE_STOPS) == null) {
            style.addLayer(
                CircleLayer(LAYER_ROUTE_STOPS, SRC_ROUTE_STOPS).withProperties(
                    circleRadius(5.2f),
                    circleColor(Color.WHITE),
                    circleStrokeColor(Color.parseColor("#007AFF")),
                    circleStrokeWidth(2.6f),
                )
            )
        }
        if (style.getLayer(LAYER_SELECTED_RING) == null) {
            style.addLayer(
                CircleLayer(LAYER_SELECTED_RING, SRC_SELECTED).withProperties(
                    circleRadius(14f),
                    circleColor(Color.parseColor("#14171D")),
                    circleOpacity(0.14f),
                    circleStrokeColor(Color.parseColor("#94A3B8")),
                    circleStrokeWidth(1.8f),
                )
            )
        }
        if (style.getLayer(LAYER_SELECTED_DOT) == null) {
            style.addLayer(
                CircleLayer(LAYER_SELECTED_DOT, SRC_SELECTED).withProperties(
                    circleRadius(6.5f),
                    circleColor(Color.parseColor("#14171D")),
                    circleStrokeColor(Color.WHITE),
                    circleStrokeWidth(2.5f),
                )
            )
        }
        if (style.getLayer(LAYER_ACTIVE_HALO) == null) {
            style.addLayer(
                CircleLayer(LAYER_ACTIVE_HALO, SRC_ACTIVE).withProperties(
                    circleRadius(19f),
                    circleColor(Color.parseColor("#007AFF")),
                    circleOpacity(0.24f),
                    circleStrokeColor(Color.parseColor("#007AFF")),
                    circleStrokeWidth(1.5f),
                )
            )
        }
        if (style.getLayer(LAYER_ACTIVE_DOT) == null) {
            style.addLayer(
                CircleLayer(LAYER_ACTIVE_DOT, SRC_ACTIVE).withProperties(
                    circleRadius(7.2f),
                    circleColor(Color.parseColor("#007AFF")),
                    circleStrokeColor(Color.WHITE),
                    circleStrokeWidth(2.6f),
                )
            )
        }
        if (style.getLayer(LAYER_PREVIEW_HALO) == null) {
            style.addLayer(
                CircleLayer(LAYER_PREVIEW_HALO, SRC_PREVIEW).withProperties(
                    circleRadius(20f),
                    circleColor(Color.parseColor("#007AFF")),
                    circleOpacity(0.20f),
                    circleStrokeColor(Color.parseColor("#007AFF")),
                    circleStrokeWidth(2.0f),
                )
            )
        }
        if (style.getLayer(LAYER_PREVIEW_DOT) == null) {
            style.addLayer(
                CircleLayer(LAYER_PREVIEW_DOT, SRC_PREVIEW).withProperties(
                    circleRadius(8.0f),
                    circleColor(Color.parseColor("#007AFF")),
                    circleStrokeColor(Color.WHITE),
                    circleStrokeWidth(3.0f),
                )
            )
        }
    }

    private fun updateMarkerSources(
        style: Style,
        selectedPoint: GeoPoint,
        previewPoint: GeoPoint?,
        activeMockPoint: GeoPoint?,
        routePoints: List<GeoPoint>,
        routeStopPoints: List<GeoPoint>,
        isMockRunning: Boolean,
        tileSystem: CoordinateSystem,
    ) {
        val routeSource = style.getSourceAs<GeoJsonSource>(SRC_ROUTE)
        val routeStartSource = style.getSourceAs<GeoJsonSource>(SRC_ROUTE_START)
        val routeEndSource = style.getSourceAs<GeoJsonSource>(SRC_ROUTE_END)
        val routeStopsSource = style.getSourceAs<GeoJsonSource>(SRC_ROUTE_STOPS)
        if (routePoints.size >= 2) {
            val projectedPoints = routePoints.map { pt ->
                val proj = pt.toSystem(tileSystem)
                Point.fromLngLat(proj.longitude, proj.latitude)
            }
            routeSource?.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(projectedPoints)))
            routeStartSource?.setGeoJson(Feature.fromGeometry(projectedPoints.first()))
            routeEndSource?.setGeoJson(Feature.fromGeometry(projectedPoints.last()))
        } else {
            val emptyFc = FeatureCollection.fromFeatures(emptyArray())
            routeSource?.setGeoJson(emptyFc)
            routeStartSource?.setGeoJson(emptyFc)
            routeEndSource?.setGeoJson(emptyFc)
        }
        if (routeStopPoints.isNotEmpty()) {
            val stopFeatures = routeStopPoints.map { pt ->
                val proj = pt.toSystem(tileSystem)
                Feature.fromGeometry(Point.fromLngLat(proj.longitude, proj.latitude))
            }
            routeStopsSource?.setGeoJson(FeatureCollection.fromFeatures(stopFeatures))
        } else {
            routeStopsSource?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        }

        val selProjected = selectedPoint.toSystem(tileSystem)
        style.getSourceAs<GeoJsonSource>(SRC_SELECTED)?.setGeoJson(
            Feature.fromGeometry(Point.fromLngLat(selProjected.longitude, selProjected.latitude))
        )

        val previewSource = style.getSourceAs<GeoJsonSource>(SRC_PREVIEW)
        if (previewPoint != null) {
            val prevProjected = previewPoint.toSystem(tileSystem)
            previewSource?.setGeoJson(
                Feature.fromGeometry(Point.fromLngLat(prevProjected.longitude, prevProjected.latitude))
            )
        } else {
            previewSource?.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
        }

        val activeSource = style.getSourceAs<GeoJsonSource>(SRC_ACTIVE) ?: return
        if (isMockRunning && activeMockPoint != null) {
            val actProjected = activeMockPoint.toSystem(tileSystem)
            activeSource.setGeoJson(
                Feature.fromGeometry(Point.fromLngLat(actProjected.longitude, actProjected.latitude))
            )
        } else {
            activeSource.setGeoJson("""{"type":"FeatureCollection","features":[]}""")
        }
    }

    companion object {
        private const val SRC_ROUTE = "levior-route-source"
        private const val SRC_ROUTE_START = "levior-route-start-source"
        private const val SRC_ROUTE_END = "levior-route-end-source"
        private const val SRC_ROUTE_STOPS = "levior-route-stops-source"
        private const val SRC_SELECTED = "levior-selected-source"
        private const val SRC_ACTIVE = "levior-active-source"
        private const val SRC_PREVIEW = "levior-preview-source"
        private const val LAYER_ROUTE_CASING = "levior-route-casing"
        private const val LAYER_ROUTE_LINE = "levior-route-line"
        private const val LAYER_ROUTE_START = "levior-route-start-dot"
        private const val LAYER_ROUTE_END = "levior-route-end-dot"
        private const val LAYER_ROUTE_STOPS = "levior-route-stops-dot"
        private const val LAYER_SELECTED_RING = "levior-selected-ring"
        private const val LAYER_SELECTED_DOT = "levior-selected-dot"
        private const val LAYER_ACTIVE_HALO = "levior-active-halo"
        private const val LAYER_ACTIVE_DOT = "levior-active-dot"
        private const val LAYER_PREVIEW_HALO = "levior-preview-halo"
        private const val LAYER_PREVIEW_DOT = "levior-preview-dot"
    }
}
