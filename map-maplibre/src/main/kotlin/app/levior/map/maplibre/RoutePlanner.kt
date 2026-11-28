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
 * Multi-source road route planner:
 * 1. AMap Direction API (100% Mainland China direct, GCJ-02 -> WGS-84) when user configured AMap Web Key.
 * 2. Free OSRM public routing server (foot / bike / driving, WGS-84).
 * 3. Offline straight-line segmented fallback so route simulation always succeeds even without network.
 */
internal class RoutePlanner(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun plan(
        start: GeoPoint,
        end: GeoPoint,
        profile: RouteProfile,
        auth: SearchAuthConfig,
        routeName: String,
    ): SimulatedRoute {
        val startWgs = start.toWgs84()
        val endWgs = end.toWgs84()

        if (auth.amapWebKey.isNotBlank()) {
            runCatching { planWithAmap(startWgs, endWgs, profile, auth.amapWebKey, routeName) }
                .getOrNull()
                ?.takeIf { it.isPlayable }
                ?.let { return it }
        }

        runCatching { planWithOsrm(startWgs, endWgs, profile, routeName) }
            .getOrNull()
            ?.takeIf { it.isPlayable }
            ?.let { return it }

        return buildInterpolatedFallback(startWgs, endWgs, routeName)
    }

    private fun planWithAmap(
        startWgs: GeoPoint,
        endWgs: GeoPoint,
        profile: RouteProfile,
        apiKey: String,
        routeName: String,
    ): SimulatedRoute? {
        val orig = startWgs.toGcj02()
        val dest = endWgs.toGcj02()
        val origParam = String.format(Locale.US, "%.6f,%.6f", orig.longitude, orig.latitude)
        val destParam = String.format(Locale.US, "%.6f,%.6f", dest.longitude, dest.latitude)

        val endpoint = when (profile) {
            RouteProfile.WALK -> "https://restapi.amap.com/v3/direction/walking"
            RouteProfile.CYCLE -> "https://restapi.amap.com/v4/direction/bicycling"
            RouteProfile.DRIVE -> "https://restapi.amap.com/v3/direction/driving"
        }

        val url = endpoint.toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey)
            .addQueryParameter("origin", origParam)
            .addQueryParameter("destination", destParam)
            .build()

        val req = Request.Builder().url(url).build()
        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        val root = json.parseToJsonElement(body).jsonObject
        val paths = if (profile == RouteProfile.CYCLE) {
            root["data"]?.jsonObject?.get("paths")?.jsonArray
        } else {
            root["route"]?.jsonObject?.get("paths")?.jsonArray
        } ?: return null

        val firstPath = paths.firstOrNull()?.jsonObject ?: return null
        val steps = firstPath["steps"]?.jsonArray ?: return null
        val pts = mutableListOf<GeoPoint>()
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
        if (pts.size < 2) return null
        return SimulatedRoute(
            name = routeName,
            waypoints = pts,
            totalDistanceMeters = RouteInterpolator.computeTotalDistance(pts),
            source = "高德${profile.label}路线",
        )
    }

    private fun planWithOsrm(
        startWgs: GeoPoint,
        endWgs: GeoPoint,
        profile: RouteProfile,
        routeName: String,
    ): SimulatedRoute? {
        val coords = String.format(
            Locale.US,
            "%.6f,%.6f;%.6f,%.6f",
            startWgs.longitude,
            startWgs.latitude,
            endWgs.longitude,
            endWgs.latitude,
        )
        val url = "https://router.project-osrm.org/route/v1/${profile.osrmProfile}/$coords"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("overview", "full")
            .addQueryParameter("geometries", "geojson")
            .build()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Levior/1.1 (Android)")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        val root = json.parseToJsonElement(body).jsonObject
        val routes = root["routes"]?.jsonArray ?: return null
        val coordsArr = routes.firstOrNull()
            ?.jsonObject?.get("geometry")
            ?.jsonObject?.get("coordinates")
            ?.jsonArray ?: return null

        val pts = mutableListOf<GeoPoint>()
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

    private fun buildInterpolatedFallback(
        startWgs: GeoPoint,
        endWgs: GeoPoint,
        routeName: String,
    ): SimulatedRoute {
        val dist = CoordinateConverter.distanceMeters(startWgs, endWgs)
        val segments = (dist / 25.0).toInt().coerceIn(2, 80)
        val pts = (0..segments).map { idx ->
            val t = idx.toDouble() / segments.toDouble()
            GeoPoint(
                latitude = startWgs.latitude + (endWgs.latitude - startWgs.latitude) * t,
                longitude = startWgs.longitude + (endWgs.longitude - startWgs.longitude) * t,
                system = CoordinateSystem.WGS84,
            )
        }
        return SimulatedRoute(
            name = routeName,
            waypoints = pts,
            totalDistanceMeters = RouteInterpolator.computeTotalDistance(pts),
            source = "直线插值",
        )
    }
}
