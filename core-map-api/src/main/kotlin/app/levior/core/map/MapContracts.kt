package app.levior.core.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.levior.core.model.AppReleaseInfo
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
        routeStopPoints: List<GeoPoint> = emptyList(),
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

    /** Plans a multi-stop road-following or direct route across [stops] (2..20 stops). */
    suspend fun planMultiStopRoute(
        stops: List<GeoPoint>,
        profile: RouteProfile,
        auth: SearchAuthConfig,
        routeName: String = "模拟路线",
    ): Result<SimulatedRoute> = Result.failure(UnsupportedOperationException("Route planning unavailable"))

    /** Convenience 2-point wrapper delegating to [planMultiStopRoute]. */
    suspend fun planRoute(
        start: GeoPoint,
        end: GeoPoint,
        profile: RouteProfile,
        auth: SearchAuthConfig,
        routeName: String = "模拟路线",
    ): Result<SimulatedRoute> = planMultiStopRoute(listOf(start, end), profile, auth, routeName)

    /** Queries real-world ground elevation (meters above sea level) for [point] using China-direct public DEM APIs. */
    suspend fun fetchElevationMeters(point: GeoPoint): Double? = null

    /** Checks GitHub Releases for a newer Levior APK matching [preferredAbi]. */
    suspend fun checkLatestRelease(
        currentVersion: String,
        preferredAbi: String,
    ): Result<AppReleaseInfo> = Result.failure(UnsupportedOperationException("Update check unavailable"))
}
