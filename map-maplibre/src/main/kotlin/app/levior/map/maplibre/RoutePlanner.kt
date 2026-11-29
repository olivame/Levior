package app.levior.map.maplibre

import app.levior.core.map.SearchAuthConfig
import app.levior.core.model.CoordinateConverter
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.RouteInterpolator
import app.levior.core.model.RouteProfile
import app.levior.core.model.SimulatedRoute
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Multi-stop (2..20 stops) road & freehand route planner:
 * 1. RouteProfile.DIRECT -> smooth segmented polyline across all user stops.
 * 2. AMap Direction API (100% Mainland China direct, GCJ-02 -> WGS-84) per leg when AMap Web Key is set.
 * 3. Free OSRM public routing server (supports N stops in a single HTTP request).
 * 4. Offline straight-line segmented fallback.
 * Automatically enriches the planned route with real-world DEM elevations when reachable.
 */
internal class RoutePlanner(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build(),
    private val elevationClient: ElevationAndUpdateClient = ElevationAndUpdateClient(client),
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun plan(
        stops: List<GeoPoint>,
        profile: RouteProfile,
        auth: SearchAuthConfig,
        routeName: String,
    ): SimulatedRoute {
        val cleanStops = stops.map { it.toWgs84() }.filter { it.isValid }
        require(cleanStops.size >= 2) { "At least 2 valid stops required" }

        val rawRoute = when {
            profile == RouteProfile.DIRECT -> buildDirectMultiStop(cleanStops, routeName, source = "自由折线")
            else -> {
                val fromAmap = if (auth.amapWebKey.isNotBlank()) {
                    runCatching { planMultiStopWithAmap(cleanStops, profile, auth.amapWebKey, routeName) }
                        .getOrNull()
                        ?.takeIf { it.isPlayable }
                } else {
                    null
                }
                fromAmap
                    ?: runCatching { planMultiStopWithOsrm(cleanStops, profile, routeName) }
                        .getOrNull()
                        ?.takeIf { it.isPlayable }
                    ?: buildDirectMultiStop(cleanStops, routeName, source = "直线插值")
            }
        }

        val elevations = runCatching { elevationClient.enrichRouteElevations(rawRoute.waypoints) }
            .getOrDefault(emptyList())
        return if (elevations.size == rawRoute.waypoints.size) {
            rawRoute.copy(waypointElevations = elevations)
        } else {
            rawRoute
        }
    }

    private fun planMultiStopWithAmap(
        stopsWgs: List<GeoPoint>,
        profile: RouteProfile,
        apiKey: String,
        routeName: String,
    ): SimulatedRoute? {
        val combined = ArrayList<GeoPoint>()
        for (i in 0 until stopsWgs.lastIndex) {
            val legPts = fetchAmapLeg(stopsWgs[i], stopsWgs[i + 1], profile, apiKey) ?: return null
            for (pt in legPts) {
                if (combined.isEmpty() || CoordinateConverter.distanceMeters(combined.last(), pt) >= 0.8) {
                    combined.add(pt)
                }
            }
        }
        if (combined.size < 2) return null
        return SimulatedRoute(
            name = routeName,
            waypoints = combined,
            totalDistanceMeters = RouteInterpolator.computeTotalDistance(combined),
            source = "高德${profile.label}路线",
        )
    }

    private fun fetchAmapLeg(
        startWgs: GeoPoint,
        endWgs: GeoPoint,
        profile: RouteProfile,
        apiKey: String,
    ): List<GeoPoint>? {
        val orig = startWgs.toGcj02()
        val dest = endWgs.toGcj02()
        val origParam = String.format(Locale.US, "%.6f,%.6f", orig.longitude, orig.latitude)
        val destParam = String.format(Locale.US, "%.6f,%.6f", dest.longitude, dest.latitude)

        val endpoint = when (profile) {
            RouteProfile.WALK, RouteProfile.DIRECT -> "https://restapi.amap.com/v3/direction/walking"
            RouteProfile.CYCLE -> "https://restapi.amap.com/v4/direction/bicycling"
            RouteProfile.DRIVE -> "https://restapi.amap.com/v3/direction/driving"
        }

        val url = endpoint.toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey)
            .addQueryParameter("origin", origParam)
            .addQueryParameter("destination", destParam)
            .build()

        val body = client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        val root = json.parseToJsonElement(body).jsonObject
        val paths = if (profile == RouteProfile.CYCLE) {
            root["data"]?.jsonObject?.get("paths")?.jsonArray
        } else {
            root["route"]?.jsonObject?.get("paths")?.jsonArray
        } ?: return null

        val steps = paths.firstOrNull()?.jsonObject?.get("steps")?.jsonArray ?: return null
        val pts = ArrayList<GeoPoint>()
        for (stepEl in steps) {
            val polyline = stepEl.jsonObject["polyline"]?.jsonPrimitive?.contentOrNull ?: continue
            polyline.split(";").forEach { pair ->
                val parts = pair.split(",")
                if (parts.size == 2) {
                    val lon = parts[0].toDoubleOrNull()
                    val lat = parts[1].toDoubleOrNull()
                    if (lat != null && lon != null) {
                        val wgs = GeoPoint(lat, lon, CoordinateSystem.GCJ02).toWgs84()
                        if (wgs.isValid && (pts.isEmpty() || CoordinateConverter.distanceMeters(pts.last(), wgs) >= 0.8)) {
                            pts.add(wgs)
                        }
                    }
                }
            }
        }
        return pts.takeIf { it.size >= 2 }
    }

    private fun planMultiStopWithOsrm(
        stopsWgs: List<GeoPoint>,
        profile: RouteProfile,
        routeName: String,
    ): SimulatedRoute? {
        val coords = stopsWgs.joinToString(";") { pt ->
            String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
        }
        val url = "https://router.project-osrm.org/route/v1/${profile.osrmProfile}/$coords"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("overview", "full")
            .addQueryParameter("geometries", "geojson")
            .build()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Levior/1.2 (Android)")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        val root = json.parseToJsonElement(body).jsonObject
        val coordsArr = root["routes"]?.jsonArray
            ?.firstOrNull()
            ?.jsonObject?.get("geometry")
            ?.jsonObject?.get("coordinates")
            ?.jsonArray ?: return null

        val pts = ArrayList<GeoPoint>()
        for (coordEl in coordsArr) {
            val pair = coordEl.jsonArray
            if (pair.size >= 2) {
                val lon = pair[0].jsonPrimitive.doubleOrNull
                val lat = pair[1].jsonPrimitive.doubleOrNull
                if (lat != null && lon != null) {
                    val p = GeoPoint(lat, lon, CoordinateSystem.WGS84)
                    if (p.isValid && (pts.isEmpty() || CoordinateConverter.distanceMeters(pts.last(), p) >= 0.8)) {
                        pts.add(p)
                    }
                }
            }
        }
        if (pts.size < 2) return null
        return SimulatedRoute(
            name = routeName,
            waypoints = pts,
            totalDistanceMeters = RouteInterpolator.computeTotalDistance(pts),
            source = "OSRM ${profile.label}路线",
        )
    }

    private fun buildDirectMultiStop(
        stopsWgs: List<GeoPoint>,
        routeName: String,
        source: String,
    ): SimulatedRoute {
        val pts = ArrayList<GeoPoint>()
        for (i in 0 until stopsWgs.lastIndex) {
            val a = stopsWgs[i]
            val b = stopsWgs[i + 1]
            val dist = CoordinateConverter.distanceMeters(a, b)
            val segments = (dist / 25.0).toInt().coerceIn(1, 60)
            val endIdx = if (i == stopsWgs.lastIndex - 1) segments else segments - 1
            for (idx in 0..endIdx) {
                val t = idx.toDouble() / segments.toDouble()
                pts.add(
                    GeoPoint(
                        latitude = a.latitude + (b.latitude - a.latitude) * t,
                        longitude = a.longitude + (b.longitude - a.longitude) * t,
                        system = CoordinateSystem.WGS84,
                    )
                )
            }
        }
        return SimulatedRoute(
            name = routeName,
            waypoints = pts,
            totalDistanceMeters = RouteInterpolator.computeTotalDistance(pts),
            source = source,
        )
    }
}
