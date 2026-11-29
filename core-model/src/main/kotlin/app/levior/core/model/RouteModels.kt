package app.levior.core.model

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Serializable
enum class RouteLoopMode(val label: String) {
    ONCE("到达停止"),
    LOOP("循环"),
    PING_PONG("折返"),
}

@Serializable
enum class RouteProfile(val label: String, val osrmProfile: String, val defaultMode: MotionMode) {
    WALK("步行", "foot", MotionMode.WALK),
    CYCLE("骑行", "bike", MotionMode.CYCLE),
    DRIVE("驾车", "driving", MotionMode.DRIVE),
    DIRECT("自由折线", "direct", MotionMode.WALK),
}

@Serializable
data class SimulatedRoute(
    val name: String,
    val waypoints: List<GeoPoint>,
    val totalDistanceMeters: Double,
    val source: String = "路线规划",
    val waypointElevations: List<Double> = emptyList(),
) {
    val isPlayable: Boolean get() = waypoints.size >= 2 && totalDistanceMeters > 0.5
}

data class SavedRoute(
    val id: Long = 0L,
    val name: String,
    val route: SimulatedRoute,
    val groupName: String = "",
    val pinned: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

data class RouteStop(
    val id: Long,
    val point: GeoPoint? = null,
    val name: String = "",
)

data class RoutePlaybackState(
    val route: SimulatedRoute,
    val distanceTraveledMeters: Double = 0.0,
    val speedMultiplier: Float = 1.0f,
    val loopMode: RouteLoopMode = RouteLoopMode.ONCE,
    val isReversing: Boolean = false,
    val isFinished: Boolean = false,
) {
    val progress: Float
        get() = if (route.totalDistanceMeters <= 0.0) 0f
        else (distanceTraveledMeters / route.totalDistanceMeters).toFloat().coerceIn(0f, 1f)
}

data class RouteSample(
    val point: GeoPoint,
    val bearingDegrees: Float,
    val elevationMeters: Double? = null,
)

object RoutePointCompactCodec {
    fun encode(points: List<GeoPoint>, elevations: List<Double> = emptyList()): String {
        return points.mapIndexed { idx, raw ->
            val wgs = raw.toWgs84()
            val lat = String.format(Locale.US, "%.6f", wgs.latitude)
            val lon = String.format(Locale.US, "%.6f", wgs.longitude)
            val ele = elevations.getOrNull(idx)?.takeIf { it.isFinite() }
            if (ele != null) {
                "$lat,$lon,${String.format(Locale.US, "%.1f", ele)}"
            } else {
                "$lat,$lon"
            }
        }.joinToString(";")
    }

    fun decode(encoded: String): Pair<List<GeoPoint>, List<Double>> {
        if (encoded.isBlank()) return emptyList<GeoPoint>() to emptyList()
        val pts = ArrayList<GeoPoint>()
        val eles = ArrayList<Double>()
        var allHaveEle = true
        for (token in encoded.split(";")) {
            val parts = token.trim().split(",")
            if (parts.size < 2) continue
            val lat = parts[0].toDoubleOrNull() ?: continue
            val lon = parts[1].toDoubleOrNull() ?: continue
            val p = GeoPoint(lat, lon, CoordinateSystem.WGS84)
            if (!p.isValid) continue
            pts.add(p)
            val ele = parts.getOrNull(2)?.toDoubleOrNull()
            if (ele != null && ele.isFinite()) {
                eles.add(ele)
            } else {
                allHaveEle = false
            }
        }
        return pts to (if (allHaveEle && eles.size == pts.size) eles else emptyList())
    }
}

object RouteInterpolator {

    fun computeTotalDistance(points: List<GeoPoint>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 0 until points.lastIndex) {
            sum += CoordinateConverter.distanceMeters(points[i], points[i + 1])
        }
        return sum
    }

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Float {
        val a = from.toWgs84()
        val b = to.toWgs84()
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
        return if (deg.isFinite()) deg.toFloat() else 0f
    }

    /**
     * Samples the interpolated WGS-84 position, travel bearing, and optional elevation at [distanceMeters].
     */
    fun sampleAt(route: SimulatedRoute, distanceMeters: Double, reversing: Boolean = false): RouteSample {
        val pts = route.waypoints
        val eles = route.waypointElevations
        val hasEles = eles.size == pts.size && pts.isNotEmpty()
        require(pts.isNotEmpty()) { "Route must contain at least one waypoint" }
        if (pts.size == 1 || route.totalDistanceMeters <= 0.0) {
            return RouteSample(pts.first().toWgs84(), 0f, if (hasEles) eles.first() else null)
        }

        val clamped = distanceMeters.coerceIn(0.0, route.totalDistanceMeters)
        var acc = 0.0
        for (i in 0 until pts.lastIndex) {
            val a = pts[i].toWgs84()
            val b = pts[i + 1].toWgs84()
            val seg = CoordinateConverter.distanceMeters(a, b)
            if (seg <= 1e-6) continue
            if (acc + seg >= clamped || i == pts.lastIndex - 1) {
                val t = ((clamped - acc) / seg).coerceIn(0.0, 1.0)
                val lat = a.latitude + (b.latitude - a.latitude) * t
                val lon = a.longitude + (b.longitude - a.longitude) * t
                val ele = if (hasEles) eles[i] + (eles[i + 1] - eles[i]) * t else null
                val forwardBearing = bearingDegrees(a, b)
                val heading = if (reversing) (forwardBearing + 180f) % 360f else forwardBearing
                return RouteSample(
                    point = GeoPoint(lat, lon, CoordinateSystem.WGS84),
                    bearingDegrees = heading,
                    elevationMeters = ele,
                )
            }
            acc += seg
        }
        val last = pts.last().toWgs84()
        val prev = pts[pts.lastIndex - 1].toWgs84()
        val forward = bearingDegrees(prev, last)
        return RouteSample(
            point = last,
            bearingDegrees = if (reversing) (forward + 180f) % 360f else forward,
            elevationMeters = if (hasEles) eles.last() else null,
        )
    }

    /**
     * Advances [state] by [stepMeters], respecting ONCE / LOOP / PING_PONG loop semantics.
     */
    fun advance(state: RoutePlaybackState, stepMeters: Double): RoutePlaybackState {
        val total = state.route.totalDistanceMeters
        if (total <= 0.0 || stepMeters <= 0.0 || state.isFinished) return state

        var pos = state.distanceTraveledMeters
        var rev = state.isReversing

        if (!rev) {
            pos += stepMeters
            if (pos >= total) {
                when (state.loopMode) {
                    RouteLoopMode.ONCE -> return state.copy(distanceTraveledMeters = total, isFinished = true)
                    RouteLoopMode.LOOP -> pos %= total
                    RouteLoopMode.PING_PONG -> {
                        val overflow = pos - total
                        pos = (total - overflow).coerceIn(0.0, total)
                        rev = true
                    }
                }
            }
        } else {
            pos -= stepMeters
            if (pos <= 0.0) {
                when (state.loopMode) {
                    RouteLoopMode.ONCE -> return state.copy(distanceTraveledMeters = 0.0, isFinished = true)
                    RouteLoopMode.LOOP -> pos = (total + pos).coerceIn(0.0, total)
                    RouteLoopMode.PING_PONG -> {
                        pos = (-pos).coerceIn(0.0, total)
                        rev = false
                    }
                }
            }
        }
        return state.copy(
            distanceTraveledMeters = pos.coerceIn(0.0, total),
            isReversing = rev,
            isFinished = false,
        )
    }
}
