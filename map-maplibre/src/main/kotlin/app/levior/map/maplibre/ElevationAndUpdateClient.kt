package app.levior.map.maplibre

import app.levior.core.model.AppReleaseInfo
import app.levior.core.model.GeoPoint
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * China-direct public DEM elevation lookup (Open-Meteo Elevation API, fallback Open-Elevation)
 * + lightweight GitHub Releases update checker with ABI-aware APK selection.
 */
internal class ElevationAndUpdateClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun fetchElevationMeters(point: GeoPoint): Double? {
        return fetchBatchElevations(listOf(point.toWgs84()))?.firstOrNull()
    }

    /**
     * Fetches elevations for an arbitrary list of route waypoints in a SINGLE HTTP request
     * by sampling up to 48 key points and linearly interpolating intermediate points.
     */
    fun enrichRouteElevations(waypoints: List<GeoPoint>): List<Double> {
        if (waypoints.isEmpty()) return emptyList()
        if (waypoints.size <= MAX_BATCH_POINTS) {
            val res = fetchBatchElevations(waypoints)
            return if (res != null && res.size == waypoints.size) res else emptyList()
        }

        // Sample evenly spaced indices across long routes so 1 single HTTP call covers 1000+ points
        val sampleCount = MAX_BATCH_POINTS
        val sampledIndices = IntArray(sampleCount) { i ->
            ((i.toDouble() / (sampleCount - 1)) * waypoints.lastIndex).roundToInt().coerceIn(0, waypoints.lastIndex)
        }.distinct().toIntArray()

        val sampledPoints = sampledIndices.map { waypoints[it] }
        val sampledEles = fetchBatchElevations(sampledPoints) ?: return emptyList()
        if (sampledEles.size != sampledIndices.size) return emptyList()

        val full = DoubleArray(waypoints.size)
        for (seg in 0 until sampledIndices.size - 1) {
            val startIdx = sampledIndices[seg]
            val endIdx = sampledIndices[seg + 1]
            val startEle = sampledEles[seg]
            val endEle = sampledEles[seg + 1]
            val span = (endIdx - startIdx).coerceAtLeast(1)
            for (k in startIdx..endIdx) {
                val t = (k - startIdx).toDouble() / span.toDouble()
                full[k] = startEle + (endEle - startEle) * t
            }
        }
        return full.toList()
    }

    private fun fetchBatchElevations(points: List<GeoPoint>): List<Double>? {
        if (points.isEmpty()) return null
        runCatching { fetchOpenMeteo(points) }.getOrNull()?.let { return it }
        if (points.size == 1) {
            runCatching { fetchOpenElevationSingle(points.first()) }.getOrNull()?.let { return listOf(it) }
        }
        return null
    }

    private fun fetchOpenMeteo(points: List<GeoPoint>): List<Double>? {
        val lats = points.joinToString(",") { String.format(Locale.US, "%.5f", it.toWgs84().latitude) }
        val lons = points.joinToString(",") { String.format(Locale.US, "%.5f", it.toWgs84().longitude) }
        val url = "https://api.open-meteo.com/v1/elevation".toHttpUrl().newBuilder()
            .addQueryParameter("latitude", lats)
            .addQueryParameter("longitude", lons)
            .build()

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Levior/1.2 (Android)")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        val arr = json.parseToJsonElement(body).jsonObject["elevation"]?.jsonArray ?: return null
        val values = arr.mapNotNull { it.jsonPrimitive.doubleOrNull?.takeIf { v -> v.isFinite() } }
        return values.takeIf { it.size == points.size }
    }

    private fun fetchOpenElevationSingle(point: GeoPoint): Double? {
        val wgs = point.toWgs84()
        val loc = String.format(Locale.US, "%.5f,%.5f", wgs.latitude, wgs.longitude)
        val url = "https://api.open-elevation.com/api/v1/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("locations", loc)
            .build()

        val body = client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }
        val first = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        return first["elevation"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() }
    }

    fun checkLatestRelease(currentVersion: String, preferredAbi: String): AppReleaseInfo {
        val req = Request.Builder()
            .url("https://api.github.com/repos/olivame/Levior/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Levior/$currentVersion (Android)")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string() ?: error("Empty response")
        }

        val root = json.parseToJsonElement(body).jsonObject
        val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val latestVer = tagName.removePrefix("v").removePrefix("V").trim()
        val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull
            ?: "https://github.com/olivame/Levior/releases/latest"
        val notes = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val assets = root["assets"]?.jsonArray.orEmpty()

        data class AssetCandidate(val name: String, val url: String, val size: Long)
        val apkAssets = assets.mapNotNull { el ->
            val obj = el.jsonObject
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (!name.endsWith(".apk", ignoreCase = true)) return@mapNotNull null
            val dl = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val sz = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
            AssetCandidate(name, dl, sz)
        }

        val chosen = apkAssets.firstOrNull { it.name.contains(preferredAbi, ignoreCase = true) }
            ?: apkAssets.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apkAssets.firstOrNull()

        return AppReleaseInfo(
            latestTag = tagName.ifBlank { "v$latestVer" },
            latestVersion = latestVer,
            hasUpdate = compareSemver(latestVer, currentVersion) > 0,
            downloadUrl = chosen?.url ?: htmlUrl,
            assetName = chosen?.name ?: "",
            assetSizeBytes = chosen?.size ?: 0L,
            releasePageUrl = htmlUrl,
            notes = notes,
        )
    }

    companion object {
        private const val MAX_BATCH_POINTS = 48

        internal fun compareSemver(a: String, b: String): Int {
            val cleanA = a.trim().removePrefix("v").removePrefix("V").substringBefore("-")
            val cleanB = b.trim().removePrefix("v").removePrefix("V").substringBefore("-")
            val partsA = cleanA.split(".").map { it.toIntOrNull() ?: 0 }
            val partsB = cleanB.split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }
    }
}
