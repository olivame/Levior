package app.levior.core.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.levior.core.model.GeoPoint
import app.levior.core.model.GeocodedPlace
import app.levior.core.model.MapStylePreset
import app.levior.core.model.RouteProfile
import app.levior.core.model.SimulatedRoute

data class MapCameraTarget(
    val center: GeoPoint,
    val zoom: Double = 15.0,
    val animate: Boolean = true,
    val requestId: Long = 0L,
)

data class MapStyleConfig(
    val preset: MapStylePreset = MapStylePreset.STANDARD,
    val customStyleUrl: String = "",
    val tiandituToken: String = "",
)

data class SearchAuthConfig(
    val amapWebKey: String = "",
    val tiandituToken: String = "",
)

/**
 * Pluggable map canvas contract.
 * Implementations handle tile coordinate bridging (e.g., GCJ-02 <-> WGS-84) internally
 * so callers always work in canonical WGS-84 coordinates with zero offset.
 */
interface MapCanvasRenderer {
    @Composable
    fun RenderMap(
        modifier: Modifier,
        styleConfig: MapStyleConfig,
        useTextureMode: Boolean,
        cameraTarget: MapCameraTarget,
        selectedPoint: GeoPoint,
        previewPoint: GeoPoint?,
        activeMockPoint: GeoPoint?,
        routePoints: List<GeoPoint> = emptyList(),
        isMockRunning: Boolean,
        onMapTap: () -> Unit,
        onMapLongPress: (GeoPoint) -> Unit,
        onCameraIdle: (GeoPoint, Double) -> Unit,
    )
}

data class KeyValidationResult(
    val valid: Boolean,
    val message: String,
)

interface GeocodingService {
    suspend fun suggest(
        query: String,
        biasCenter: GeoPoint?,
        auth: SearchAuthConfig,
    ): Result<List<GeocodedPlace>>

    suspend fun search(
        query: String,
        biasCenter: GeoPoint?,
        auth: SearchAuthConfig,
    ): Result<List<GeocodedPlace>>

    suspend fun reverseGeocode(
        point: GeoPoint,
        auth: SearchAuthConfig,
    ): Result<GeocodedPlace?>

    suspend fun validateAmapWebKey(apiKey: String): KeyValidationResult

    /** Fast local check (0ms, no network) to decide if clipboard text may contain a shared map link or coordinate. */
    fun looksLikeShareText(rawText: String): Boolean = false

    /** Resolves shared map text / short links (AMap, Baidu, Tencent, Google, Apple, geo:, coords) into a canonical WGS-84 place. */
    suspend fun resolveShareText(rawText: String, biasCenter: GeoPoint? = null): GeocodedPlace? = null

    /** Plans a road-following route between [start] and [end], falling back gracefully to straight interpolation offline. */
    suspend fun planRoute(
        start: GeoPoint,
        end: GeoPoint,
        profile: RouteProfile,
        auth: SearchAuthConfig,
        routeName: String = "模拟路线",
    ): Result<SimulatedRoute> = Result.failure(UnsupportedOperationException("Route planning unavailable"))
}
