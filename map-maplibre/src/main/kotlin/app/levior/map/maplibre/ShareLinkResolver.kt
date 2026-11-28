package app.levior.map.maplibre

import app.levior.core.model.CoordinateConverter
import app.levior.core.model.CoordinateParser
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.GeocodedPlace
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.exp

/**
 * Resolves shared map snippets & short links (AMap, Baidu, Tencent/WeChat, Meituan/Dianping,
 * Google Maps, Apple Maps, geo: URIs, and plain coordinates) into a canonical WGS-84 GeocodedPlace.
 *
 * Designed for zero-latency local extraction first, falling back to safe, hop-limited HTTP redirect
 * inspection only when a recognized map/share URL is present.
 */
internal class ShareLinkResolver(
    private val httpClient: OkHttpClient = defaultClient(),
) {

    fun looksLikeShareText(rawText: String): Boolean {
        val text = rawText.trim()
        if (text.length < 5 || text.length > 2_000) return false
        if (CoordinateParser.parse(text) != null) return true
        if (geoUriRegex.containsMatchIn(text)) return true
        val url = extractFirstUrl(text) ?: return false
        val lower = url.lowercase()
        if (knownShareDomains.any { lower.contains(it) }) return true
        return explicitCoordParamRegex.containsMatchIn(url)
    }

    fun resolve(rawText: String, biasCenter: GeoPoint? = null): GeocodedPlace? {
        val text = rawText.trim()
        if (text.isEmpty() || text.length > 2_000) return null

        // 1. Instant local extraction (coords, geo:, full map URLs with embedded coordinates)
        extractLocal(text, rawUrl = extractFirstUrl(text), biasCenter = biasCenter)?.let { return it }

        // 2. Follow short-link HTTP redirects (e.g., surl.amap.com, j.map.baidu.com, maps.app.goo.gl)
        val initialUrl = extractFirstUrl(text) ?: return null
        if (!isKnownShareHost(initialUrl)) return null

        return followRedirectsAndExtract(
            originalShareText = text,
            startUrl = initialUrl,
            biasCenter = biasCenter,
        )
    }

    internal fun extractLocal(
        rawText: String,
        rawUrl: String?,
        biasCenter: GeoPoint? = null,
        htmlBody: String? = null,
    ): GeocodedPlace? {
        val url = rawUrl ?: extractFirstUrl(rawText)
        val sourceInfo = detectSource(url ?: rawText)

        // Pure coordinate string (no URL)
        if (url == null && htmlBody == null) {
            geoUriRegex.find(rawText)?.let { m ->
                val lat = m.groupValues[1].toDoubleOrNull()
                val lon = m.groupValues[2].toDoubleOrNull()
                val label = decodeQueryParam(m.groupValues.getOrNull(3).orEmpty()).ifBlank { "分享位置" }
                if (lat != null && lon != null) {
                    val pt = GeoPoint(lat, lon, CoordinateSystem.WGS84).takeIf { it.isValid }
                    if (pt != null) {
                        return buildPlace(label, pt, "geo 坐标", biasCenter)
                    }
                }
            }
            CoordinateParser.parse(rawText, CoordinateSystem.WGS84)?.let { pt ->
                return buildPlace("剪贴板坐标", pt, "坐标解析", biasCenter)
            }
            return null
        }

        val combinedUrl = url.orEmpty()
        val decodedUrl = safeUrlDecode(combinedUrl)

        // A. AMap wb.amap.com/?p=POI_ID,lat,lon,Name  (or lon,lat)
        amapWbParamRegex.find(decodedUrl)?.let { m ->
            val a = m.groupValues[1].toDoubleOrNull()
            val b = m.groupValues[2].toDoubleOrNull()
            val rawName = m.groupValues.getOrNull(3).orEmpty()
            if (a != null && b != null) {
                val pt = buildSmartPoint(a, b, CoordinateSystem.GCJ02)
                if (pt != null) {
                    val name = cleanPlaceName(rawName).ifBlank { extractHintName(rawText, decodedUrl, htmlBody) }
                    return buildPlace(name, pt, sourceInfo.label, biasCenter)
                }
            }
        }

        // B. Explicit x/y or lon/lat separate query params (Tencent pointx/pointy, AMap lon/lat, etc.)
        val pointX = queryValue(decodedUrl, "pointx")
            ?: queryValue(decodedUrl, "lng")
            ?: queryValue(decodedUrl, "lon")
            ?: queryValue(decodedUrl, "longitude")
        val pointY = queryValue(decodedUrl, "pointy")
            ?: queryValue(decodedUrl, "lat")
            ?: queryValue(decodedUrl, "latitude")
        if (pointX != null && pointY != null) {
            val lon = pointX.toDoubleOrNull()
            val lat = pointY.toDoubleOrNull()
            if (lat != null && lon != null) {
                val pt = buildSmartPoint(lat, lon, sourceInfo.system)
                if (pt != null) {
                    val name = extractHintName(rawText, decodedUrl, htmlBody)
                    return buildPlace(name, pt, sourceInfo.label, biasCenter)
                }
            }
        }

        // C. Google Maps !3d<lat>!4d<lon> (exact pin beats @viewport)
        googlePinRegex.find(decodedUrl)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null) {
                val pt = GeoPoint(lat, lon, CoordinateSystem.WGS84).takeIf { it.isValid }
                if (pt != null) {
                    val name = extractHintName(rawText, decodedUrl, htmlBody)
                    return buildPlace(name, pt, sourceInfo.label, biasCenter)
                }
            }
        }

        // D. Paired URL params: position=, latlng=, location=, coord=, ll=, center=, q=, @lat,lon
        urlCoordPairRegex.find(decodedUrl)?.let { m ->
            val key = m.groupValues[1].lowercase()
            val a = m.groupValues[2].toDoubleOrNull()
            val b = m.groupValues[3].toDoubleOrNull()
            if (a != null && b != null) {
                val preferLonFirst = key == "position" || key == "center" || (sourceInfo.system == CoordinateSystem.GCJ02 && key == "location")
                val pt = buildSmartPoint(a, b, sourceInfo.system, preferLonFirst = preferLonFirst)
                if (pt != null) {
                    val name = extractHintName(rawText, decodedUrl, htmlBody)
                    return buildPlace(name, pt, sourceInfo.label, biasCenter)
                }
            }
        }

        // E. Baidu Web Mercator (BD09MC) coords in URL: c=12958160,4825907 or pt=12958160,4825907
        if (sourceInfo.system == CoordinateSystem.BD09) {
            baiduMercatorRegex.find(decodedUrl)?.let { m ->
                val mx = m.groupValues[1].toDoubleOrNull()
                val my = m.groupValues[2].toDoubleOrNull()
                if (mx != null && my != null && abs(mx) > 10_000 && abs(my) > 10_000) {
                    val bd09 = baiduMercatorToBd09(mx, my)
                    if (bd09 != null && bd09.isValid) {
                        val name = extractHintName(rawText, decodedUrl, htmlBody)
                        return buildPlace(name, bd09, sourceInfo.label, biasCenter)
                    }
                }
            }
        }

        // F. Fallback scan inside lightweight HTML / JSON body (only after redirect if URL had no coords)
        if (!htmlBody.isNullOrBlank()) {
            extractFromHtmlBody(htmlBody, sourceInfo, rawText, decodedUrl, biasCenter)?.let { return it }
        }

        return null
    }

    private fun followRedirectsAndExtract(
        originalShareText: String,
        startUrl: String,
        biasCenter: GeoPoint?,
    ): GeocodedPlace? {
        var currentUrl = startUrl
        for (hop in 0 until 6) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", MOBILE_UA)
                .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .build()

            val response = runCatching { httpClient.newCall(request).execute() }.getOrNull() ?: return null
            response.use { resp ->
                val location = resp.header("Location")?.trim()
                if (resp.code in 300..399 && !location.isNullOrBlank()) {
                    val resolvedNext = resp.request.url.resolve(location)?.toString() ?: location
                    // Check redirect target URL immediately — avoids downloading heavy HTML when coords are in Location!
                    extractLocal(originalShareText, rawUrl = resolvedNext, biasCenter = biasCenter)?.let { return it }
                    currentUrl = resolvedNext
                    return@use
                }

                // Final URL reached: check URL first, then read bounded prefix of HTML body
                val finalUrl = resp.request.url.toString()
                extractLocal(originalShareText, rawUrl = finalUrl, biasCenter = biasCenter)?.let { return it }

                val bodyText = runCatching {
                    resp.body?.source()?.let { src ->
                        src.request(MAX_BODY_BYTES)
                        src.buffer.clone().readString(StandardCharsets.UTF_8)
                    }
                }.getOrNull()

                if (!bodyText.isNullOrBlank()) {
                    // Check if HTML contains a JS/meta redirect URL pointing to full map link
                    metaOrJsRedirectRegex.find(bodyText)?.groupValues?.getOrNull(1)?.let { jsUrl ->
                        val cleaned = jsUrl.replace("\\/", "/").replace("\\u0026", "&")
                        extractLocal(originalShareText, rawUrl = cleaned, biasCenter = biasCenter, htmlBody = bodyText)
                            ?.let { return it }
                    }
                    extractLocal(originalShareText, rawUrl = finalUrl, biasCenter = biasCenter, htmlBody = bodyText)
                        ?.let { return it }
                }
                return null
            }
        }
        return null
    }

    private fun extractFromHtmlBody(
        body: String,
        sourceInfo: SourceInfo,
        rawText: String,
        decodedUrl: String,
        biasCenter: GeoPoint?,
    ): GeocodedPlace? {
        // Look for embedded JSON/JS lat+lng pairs
        jsonLatLngRegex.find(body)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null) {
                val pt = buildSmartPoint(lat, lon, sourceInfo.system)
                if (pt != null) {
                    val name = extractHintName(rawText, decodedUrl, body)
                    return buildPlace(name, pt, sourceInfo.label, biasCenter)
                }
            }
        }
        jsonLngLatRegex.find(body)?.let { m ->
            val lon = m.groupValues[1].toDoubleOrNull()
            val lat = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null) {
                val pt = buildSmartPoint(lat, lon, sourceInfo.system)
                if (pt != null) {
                    val name = extractHintName(rawText, decodedUrl, body)
                    return buildPlace(name, pt, sourceInfo.label, biasCenter)
                }
            }
        }
        return null
    }

    private fun buildSmartPoint(
        first: Double,
        second: Double,
        system: CoordinateSystem,
        preferLonFirst: Boolean = false,
    ): GeoPoint? {
        if (!first.isFinite() || !second.isFinite()) return null
        val (lat, lon) = when {
            abs(first) > 90.0 && abs(first) <= 180.0 && abs(second) <= 90.0 -> second to first
            abs(second) > 90.0 && abs(second) <= 180.0 && abs(first) <= 90.0 -> first to second
            // Disambiguate Mainland China lon (72..136) vs lat (3..55)
            first in 72.0..136.0 && second in 3.0..55.0 -> second to first
            second in 72.0..136.0 && first in 3.0..55.0 -> first to second
            preferLonFirst -> second to first
            else -> first to second
        }
        if (lat == 0.0 && lon == 0.0) return null
        return GeoPoint(lat, lon, system).takeIf { it.isValid }
    }

    private fun buildPlace(
        name: String,
        rawPoint: GeoPoint,
        sourceLabel: String,
        biasCenter: GeoPoint?,
    ): GeocodedPlace {
        val wgs = rawPoint.toWgs84()
        val displayName = name.ifBlank { "分享位置" }
        return GeocodedPlace(
            name = displayName,
            address = wgs.formatTabular(5),
            point = wgs,
            category = "分享位置",
            distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, wgs) },
            source = sourceLabel,
        )
    }

    private fun extractHintName(rawText: String, decodedUrl: String, htmlBody: String?): String {
        val fromParams = listOf("name", "title", "poiname", "word", "addr", "q")
            .firstNotNullOfOrNull { key ->
                queryValue(decodedUrl, key)
                    ?.let(::cleanPlaceName)
                    ?.takeIf { it.isNotBlank() && CoordinateParser.parse(it) == null }
            }
        if (!fromParams.isNullOrBlank()) return fromParams

        if (!htmlBody.isNullOrBlank()) {
            ogTitleRegex.find(htmlBody)?.groupValues?.getOrNull(1)?.let { t ->
                val cleaned = cleanPlaceName(t)
                if (cleaned.isNotBlank()) return cleaned
            }
            htmlTitleRegex.find(htmlBody)?.groupValues?.getOrNull(1)?.let { t ->
                val cleaned = cleanPlaceName(t)
                if (cleaned.isNotBlank()) return cleaned
            }
        }

        // Extract Chinese snippet before URL in share text, e.g. "我在高德地图分享了一个位置：北京天安门 https://..."
        val textWithoutUrl = rawText.replace(urlRegex, " ").trim()
        val stripped = textWithoutUrl
            .replace(Regex("""【[^】]*】"""), " ")
            .replace(Regex("""(?:我在|分享了一个?位置|高德地图|百度地图|腾讯地图|点击查看|打开链接)[：:\s]*"""), " ")
            .trim()
            .trim(':', '：', '-', '—', '|', ' ', '“', '”', '"', '「', '」')
        if (stripped.length in 2..36 && CoordinateParser.parse(stripped) == null) {
            return stripped
        }
        return "分享位置"
    }

    private fun cleanPlaceName(raw: String): String {
        val decoded = safeUrlDecode(raw)
            .replace(Regex("""\s*[-_|–—]\s*(高德地图|百度地图|腾讯地图|Google Maps|Apple 地图|大众点评|美团).*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        return if (decoded.length > 42) decoded.take(42) else decoded
    }

    private fun queryValue(url: String, key: String): String? {
        val regex = Regex("""[?&#]${Regex.escape(key)}=([^&#]+)""", RegexOption.IGNORE_CASE)
        return regex.find(url)?.groupValues?.getOrNull(1)?.let(::decodeQueryParam)
    }

    private fun decodeQueryParam(value: String): String = safeUrlDecode(value).trim()

    private fun safeUrlDecode(input: String): String =
        runCatching { URLDecoder.decode(input, StandardCharsets.UTF_8.name()) }.getOrDefault(input)

    private fun extractFirstUrl(text: String): String? =
        urlRegex.find(text)?.value?.trimEnd(')', ']', '>', '。', '，', ',', ';', '"', '\'')

    private fun isKnownShareHost(url: String): Boolean {
        val lower = url.lowercase()
        return knownShareDomains.any { lower.contains(it) }
    }

    private fun detectSource(textOrUrl: String): SourceInfo {
        val lower = textOrUrl.lowercase()
        return when {
            lower.contains("amap.com") || lower.contains("autonavi.com") || lower.contains("高德") ->
                SourceInfo("高德分享", CoordinateSystem.GCJ02)
            lower.contains("baidu.com") || lower.contains("百度") ->
                SourceInfo("百度分享", CoordinateSystem.BD09)
            lower.contains("qq.com") || lower.contains("腾讯") ->
                SourceInfo("腾讯分享", CoordinateSystem.GCJ02)
            lower.contains("meituan.com") || lower.contains("dianping.com") || lower.contains("dpurl.cn") ->
                SourceInfo("美团/点评分享", CoordinateSystem.GCJ02)
            lower.contains("google.") || lower.contains("goo.gl") ->
                SourceInfo("Google 地图", CoordinateSystem.WGS84)
            lower.contains("apple.com") ->
                SourceInfo("Apple 地图", CoordinateSystem.WGS84)
            else -> SourceInfo("分享链接", CoordinateSystem.WGS84)
        }
    }

    /**
     * Approximate inverse projection from Baidu Web Mercator (EPSG:3857-like BD09MC meters) to BD-09 degrees.
     * Accurate to within a few meters across Mainland China for resolving Baidu short-link `c=` / `pt=` params.
     */
    internal fun baiduMercatorToBd09(x: Double, y: Double): GeoPoint? {
        val lon = x / 20037508.342789244 * 180.0
        var lat = y / 20037508.342789244 * 180.0
        lat = 180.0 / PI * (2.0 * atan(exp(lat * PI / 180.0)) - PI / 2.0)
        return GeoPoint(lat, lon, CoordinateSystem.BD09).takeIf { it.isValid }
    }

    private data class SourceInfo(
        val label: String,
        val system: CoordinateSystem,
    )

    companion object {
        private const val MAX_BODY_BYTES = 131_072L
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val knownShareDomains = listOf(
            "surl.amap.com",
            "wb.amap.com",
            "uri.amap.com",
            "m.amap.com",
            "ditu.amap.com",
            "amap.com",
            "autonavi.com",
            "j.map.baidu.com",
            "map.baidu.com",
            "api.map.baidu.com",
            "map.qq.com",
            "apis.map.qq.com",
            "maps.app.goo.gl",
            "goo.gl/maps",
            "maps.google.",
            "google.com/maps",
            "maps.apple.com",
            "dpurl.cn",
            "dianping.com",
            "meituan.com",
            "openstreetmap.org",
            "osm.org",
        )

        private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
        private val geoUriRegex = Regex("""geo:([+-]?\d{1,3}(?:\.\d+)?),([+-]?\d{1,3}(?:\.\d+)?)(?:\?q=([^&\s]+))?""", RegexOption.IGNORE_CASE)
        private val explicitCoordParamRegex = Regex("""(?:@|position=|latlng=|coord=|pointx=|ll=|center=|location=)[+-]?\d{1,3}\.\d{3,}""", RegexOption.IGNORE_CASE)
        private val amapWbParamRegex = Regex("""[?&]p=[^,&]+,([+-]?\d{1,3}\.\d{3,}),([+-]?\d{1,3}\.\d{3,})(?:,([^&#]+))?""", RegexOption.IGNORE_CASE)
        private val googlePinRegex = Regex("""!3d([+-]?\d{1,3}\.\d{3,})!4d([+-]?\d{1,3}\.\d{3,})""")
        private val urlCoordPairRegex = Regex(
            """(?:[?&#/](position|latlng|location|coord|ll|center|q)=|@)([+-]?\d{1,3}\.\d{3,})[,，%2C\s]+([+-]?\d{1,3}\.\d{3,})""",
            RegexOption.IGNORE_CASE,
        )
        private val baiduMercatorRegex = Regex("""(?:[?&#@/](?:c|pt)=)([+-]?\d{6,9}(?:\.\d+)?)[,，]([+-]?\d{6,9}(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
        private val metaOrJsRedirectRegex = Regex("""(?:location\.href\s*=\s*|url=)["']?(https?://[^"'\s<>]+)""", RegexOption.IGNORE_CASE)
        private val jsonLatLngRegex = Regex("""["'](?:lat|latitude)["']\s*[:=]\s*["']?([+-]?\d{1,2}\.\d{4,})["']?[^}]{0,80}["'](?:lng|lon|longitude)["']\s*[:=]\s*["']?([+-]?\d{1,3}\.\d{4,})["']?""", RegexOption.IGNORE_CASE)
        private val jsonLngLatRegex = Regex("""["'](?:lng|lon|longitude)["']\s*[:=]\s*["']?([+-]?\d{1,3}\.\d{4,})["']?[^}]{0,80}["'](?:lat|latitude)["']\s*[:=]\s*["']?([+-]?\d{1,2}\.\d{4,})["']?""", RegexOption.IGNORE_CASE)
        private val ogTitleRegex = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val htmlTitleRegex = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }
}
