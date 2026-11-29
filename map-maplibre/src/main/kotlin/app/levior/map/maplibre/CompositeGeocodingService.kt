package app.levior.map.maplibre

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import app.levior.core.map.GeocodingService
import app.levior.core.map.KeyValidationResult
import app.levior.core.map.SearchAuthConfig
import app.levior.core.model.AppReleaseInfo
import app.levior.core.model.CoordinateConverter
import app.levior.core.model.CoordinateParser
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.GeocodedPlace
import app.levior.core.model.RouteProfile
import app.levior.core.model.SimulatedRoute
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * China-Direct-First multi-engine geocoding & reverse-geocoding pipeline:
 * 0. 0ms local coordinate & shared-map-link parser.
 * 1. AMap Web API / Tianditu API (100% Mainland China direct, full POI) when user configures a free Key.
 * 2. Key-Free Mainland China Direct stack (zero VPN required!):
 *    - Android System Geocoder (Locale.CHINA): uses built-in domestic OEM location backend on Honor/Huawei/Xiaomi/OPPO/vivo/Samsung CN.
 *    - Photon (photon.komoot.io) for search & BigDataCloud (api.bigdatacloud.net) for zh-CN reverse geocode (verified 200 OK direct from Mainland China).
 *    - Fast-capped (3.2s) parallel Nominatim/ArcGIS boost when international network is available — never stalls Mainland China users.
 * 3. 0ms offline Chinese cities/landmarks fallback gazetteer.
 */
@Singleton
class CompositeGeocodingService @Inject constructor(
    @ApplicationContext private val appContext: Context,
) : GeocodingService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val shareLinkResolver = ShareLinkResolver()
    private val elevationAndUpdateClient = ElevationAndUpdateClient(client)
    private val routePlanner = RoutePlanner(client, elevationAndUpdateClient)

    override fun looksLikeShareText(rawText: String): Boolean =
        shareLinkResolver.looksLikeShareText(rawText)

    override suspend fun resolveShareText(rawText: String, biasCenter: GeoPoint?): GeocodedPlace? =
        withContext(Dispatchers.IO) {
            shareLinkResolver.resolve(rawText, biasCenter)
        }

    override suspend fun planMultiStopRoute(
        stops: List<GeoPoint>,
        profile: RouteProfile,
        auth: SearchAuthConfig,
        routeName: String,
    ): Result<SimulatedRoute> = withContext(Dispatchers.IO) {
        runCatching { routePlanner.plan(stops, profile, auth, routeName) }
    }

    override suspend fun fetchElevationMeters(point: GeoPoint): Double? = withContext(Dispatchers.IO) {
        runCatching { elevationAndUpdateClient.fetchElevationMeters(point) }.getOrNull()
    }

    override suspend fun checkLatestRelease(
        currentVersion: String,
        preferredAbi: String,
    ): Result<AppReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching { elevationAndUpdateClient.checkLatestRelease(currentVersion, preferredAbi) }
    }

    override suspend fun suggest(
        query: String,
        biasCenter: GeoPoint?,
        auth: SearchAuthConfig,
    ): Result<List<GeocodedPlace>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        parseLocalCoordinate(trimmed, biasCenter)?.let {
            return@withContext Result.success(listOf(it))
        }

        if (shareLinkResolver.looksLikeShareText(trimmed)) {
            shareLinkResolver.resolve(trimmed, biasCenter)?.let {
                return@withContext Result.success(listOf(it))
            }
        }

        if (auth.amapWebKey.isNotBlank()) {
            val amapTips = runCatching { searchAmapInputTips(trimmed, biasCenter, auth.amapWebKey) }
            if (amapTips.isSuccess && amapTips.getOrNull()?.isNotEmpty() == true) {
                return@withContext amapTips
            }
            val amapPoi = runCatching { searchAmapText(trimmed, biasCenter, auth.amapWebKey) }
            if (amapPoi.isSuccess && amapPoi.getOrNull()?.isNotEmpty() == true) {
                return@withContext amapPoi
            }
        }

        if (auth.tiandituToken.isNotBlank()) {
            val tdt = runCatching { searchTianditu(trimmed, biasCenter, auth.tiandituToken) }
            if (tdt.isSuccess && tdt.getOrNull()?.isNotEmpty() == true) {
                return@withContext tdt
            }
        }

        searchChinaFirstFree(trimmed, biasCenter)
    }

    override suspend fun search(
        query: String,
        biasCenter: GeoPoint?,
        auth: SearchAuthConfig,
    ): Result<List<GeocodedPlace>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        parseLocalCoordinate(trimmed, biasCenter)?.let {
            return@withContext Result.success(listOf(it))
        }

        if (shareLinkResolver.looksLikeShareText(trimmed)) {
            shareLinkResolver.resolve(trimmed, biasCenter)?.let {
                return@withContext Result.success(listOf(it))
            }
        }

        if (auth.amapWebKey.isNotBlank()) {
            val amapPoi = runCatching { searchAmapText(trimmed, biasCenter, auth.amapWebKey) }
            if (amapPoi.isSuccess && amapPoi.getOrNull()?.isNotEmpty() == true) {
                return@withContext amapPoi
            }
        }

        if (auth.tiandituToken.isNotBlank()) {
            val tdt = runCatching { searchTianditu(trimmed, biasCenter, auth.tiandituToken) }
            if (tdt.isSuccess && tdt.getOrNull()?.isNotEmpty() == true) {
                return@withContext tdt
            }
        }

        searchChinaFirstFree(trimmed, biasCenter)
    }

    override suspend fun reverseGeocode(
        point: GeoPoint,
        auth: SearchAuthConfig,
    ): Result<GeocodedPlace?> = withContext(Dispatchers.IO) {
        val wgs = point.toWgs84()

        if (auth.amapWebKey.isNotBlank()) {
            val amap = runCatching { reverseAmap(wgs, auth.amapWebKey) }
            if (amap.isSuccess && amap.getOrNull() != null) return@withContext amap
        }

        if (auth.tiandituToken.isNotBlank()) {
            val tdt = runCatching { reverseTianditu(wgs, auth.tiandituToken) }
            if (tdt.isSuccess && tdt.getOrNull() != null) return@withContext tdt
        }

        // Key-free Mainland China direct reverse geocode:
        // 1. Android System Geocoder (built-in domestic provider on Chinese OEM phones, 0 VPN, street-level)
        val systemResult = reverseSystemGeocoder(wgs)
        if (systemResult != null) return@withContext Result.success(systemResult)

        // 2. Parallel race: Nominatim (street-level when overseas reachable, 2.8s cap) + BigDataCloud (China-direct 200 OK)
        coroutineScope {
            val nomDeferred = async { withTimeoutOrNull(2_800) { runCatching { reverseNominatim(wgs) }.getOrNull() } }
            val bdcDeferred = async { withTimeoutOrNull(4_000) { runCatching { reverseBigDataCloud(wgs) }.getOrNull() } }

            val nom = nomDeferred.await()
            if (nom != null) {
                bdcDeferred.cancel()
                return@coroutineScope Result.success(nom)
            }
            val bdc = bdcDeferred.await()
            Result.success(bdc)
        }
    }

    override suspend fun validateAmapWebKey(apiKey: String): KeyValidationResult = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            return@withContext KeyValidationResult(false, "请先粘贴高德 Web 服务 Key")
        }
        runCatching {
            val url = "https://restapi.amap.com/v3/assistant/inputtips".toHttpUrl().newBuilder()
                .addQueryParameter("key", trimmed)
                .addQueryParameter("keywords", "天安门")
                .build()
            val root = executeJsonObject(url.toString())
            val status = root["status"]?.stringVal()
            val info = root["info"]?.stringVal().orEmpty()
            val infocode = root["infocode"]?.stringVal().orEmpty()
            when {
                status == "1" -> KeyValidationResult(true, "校验通过，已启用高德高精度搜索")
                info.contains("USERKEY_PLAT_NOMATCH", ignoreCase = true) || infocode == "10009" ->
                    KeyValidationResult(false, "平台类型不匹配：请在控制台新建「Web服务」类型 Key（不要选 Android / JS）")
                info.contains("INVALID_USER_KEY", ignoreCase = true) || infocode == "10001" ->
                    KeyValidationResult(false, "Key 无效，请检查是否复制完整")
                info.contains("DAILY_QUERY_OVER_LIMIT", ignoreCase = true) ->
                    KeyValidationResult(false, "该 Key 今日额度已用完")
                else -> KeyValidationResult(false, "校验失败：${info.ifBlank { "请检查网络或 Key 状态" }}")
            }
        }.getOrElse { err ->
            KeyValidationResult(false, "网络异常，无法校验：${err.message ?: "请稍后重试"}")
        }
    }

    private fun parseLocalCoordinate(input: String, biasCenter: GeoPoint?): GeocodedPlace? {
        val parsed = CoordinateParser.parse(input, CoordinateSystem.WGS84) ?: return null
        val dist = biasCenter?.let { CoordinateConverter.distanceMeters(it, parsed) }
        return GeocodedPlace(
            name = "坐标直达",
            address = parsed.formatTabular(5),
            point = parsed,
            category = "经纬度",
            distanceMeters = dist,
            source = "本地解析",
        )
    }

    // --- Key-Free China-Direct-First Pipeline ---

    private suspend fun searchChinaFirstFree(
        query: String,
        biasCenter: GeoPoint?,
    ): Result<List<GeocodedPlace>> = coroutineScope {
        val offline = ChinaOfflineGazetteer.match(query, biasCenter)
        val sysDeferred = async { searchSystemGeocoder(query, biasCenter) }
        val photonDeferred = async {
            withTimeoutOrNull(2_000) { runCatching { searchPhoton(query, biasCenter) }.getOrDefault(emptyList()) }
                .orEmpty()
        }

        // Fast path: if domestic Android system Geocoder returns rich local results quickly,
        // cancel in-flight OkHttp calls immediately (now truly cancellable via call.cancel()) and return!
        val sysResults = sysDeferred.await()
        if (sysResults.size >= 3) {
            photonDeferred.cancel()
            val merged = deduplicateAndRank(sysResults + offline, query, biasCenter)
            return@coroutineScope Result.success(merged.take(12))
        }

        val photonResults = photonDeferred.await()
        val quickMerged = deduplicateAndRank(sysResults + photonResults + offline, query, biasCenter)
        // If System + Photon + Offline already yield >= 4 hits, skip slow overseas endpoints completely!
        if (quickMerged.size >= 4) {
            return@coroutineScope Result.success(quickMerged.take(12))
        }

        val overseasResults = withTimeoutOrNull(1_800) {
            coroutineScope {
                val nom = async { runCatching { searchNominatim(query, biasCenter, bounded = biasCenter != null) }.getOrDefault(emptyList()) }
                val arc = async { runCatching { searchArcGis(query, biasCenter) }.getOrDefault(emptyList()) }
                nom.await() + arc.await()
            }
        }.orEmpty()

        val merged = mutableListOf<GeocodedPlace>()
        merged += sysResults
        merged += photonResults
        merged += overseasResults
        merged += offline

        val deduped = deduplicateAndRank(merged, query, biasCenter)
        Result.success(deduped.take(12))
    }

    // --- Android System Native Geocoder (Domestic OEM built-in provider on Honor/Huawei/Xiaomi/OPPO/vivo) ---

    private suspend fun searchSystemGeocoder(
        query: String,
        biasCenter: GeoPoint?,
    ): List<GeocodedPlace> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(appContext, Locale.CHINA)

        // 1. Try bounded local city box (~55 km) first so generic terms stay nearby
        val localAddresses = if (biasCenter != null) {
            val c = biasCenter.toWgs84()
            val span = 0.50
            querySystemGeocoderBounded(
                geocoder = geocoder,
                query = query,
                minLat = (c.latitude - span).coerceAtLeast(-90.0),
                minLon = (c.longitude - span).coerceAtLeast(-180.0),
                maxLat = (c.latitude + span).coerceAtMost(90.0),
                maxLon = (c.longitude + span).coerceAtMost(180.0),
            )
        } else {
            emptyList()
        }

        val addresses = if (localAddresses.isNotEmpty()) {
            localAddresses
        } else {
            querySystemGeocoderGlobal(geocoder, query)
        }

        return addresses.mapNotNull { addr ->
            if (!addr.hasLatitude() || !addr.hasLongitude()) return@mapNotNull null
            val wgs = GeoPoint(addr.latitude, addr.longitude, CoordinateSystem.WGS84)
            if (!wgs.isValid) return@mapNotNull null

            val title = addr.featureName?.takeIf { it.isNotBlank() && !it.all { ch -> ch.isDigit() || ch == '-' } }
                ?: addr.thoroughfare?.takeIf { it.isNotBlank() }
                ?: addr.subLocality?.takeIf { it.isNotBlank() }
                ?: addr.locality?.takeIf { it.isNotBlank() }
                ?: addr.getAddressLine(0)?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null

            val district = listOfNotNull(addr.locality, addr.subLocality)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString("")
            val fullLine = addr.getAddressLine(0)?.takeIf { it.isNotBlank() && it != title }
                ?: listOfNotNull(addr.adminArea, addr.locality, addr.subLocality, addr.thoroughfare)
                    .filter { it.isNotBlank() && it != title }
                    .distinct()
                    .joinToString(" · ")

            GeocodedPlace(
                name = title,
                address = fullLine,
                point = wgs,
                category = inferCategoryFromName(title, "地点"),
                district = district,
                distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, wgs) },
                source = "系统位置服务",
            )
        }
    }

    private suspend fun reverseSystemGeocoder(wgs: GeoPoint): GeocodedPlace? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale.CHINA)
        val addresses = withTimeoutOrNull(2_500) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine<List<Address>> { cont ->
                    runCatching {
                        geocoder.getFromLocation(wgs.latitude, wgs.longitude, 2, object : Geocoder.GeocodeListener {
                            override fun onGeocode(results: MutableList<Address>) {
                                if (cont.isActive) cont.resume(results)
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(emptyList())
                            }
                        })
                    }.onFailure {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                runCatching { geocoder.getFromLocation(wgs.latitude, wgs.longitude, 2).orEmpty() }.getOrDefault(emptyList())
            }
        }.orEmpty()

        val addr = addresses.firstOrNull() ?: return null
        val title = addr.featureName?.takeIf { it.isNotBlank() && !it.all { ch -> ch.isDigit() || ch == '-' } }
            ?: addr.thoroughfare?.takeIf { it.isNotBlank() }
            ?: addr.subLocality?.takeIf { it.isNotBlank() }
            ?: addr.locality?.takeIf { it.isNotBlank() }
            ?: return null

        val cleanAddr = listOfNotNull(addr.locality, addr.subLocality, addr.thoroughfare)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
            .ifBlank { addr.getAddressLine(0).orEmpty() }

        return GeocodedPlace(
            name = title,
            address = cleanAddr,
            point = wgs,
            district = addr.subLocality ?: addr.locality.orEmpty(),
            source = "系统逆地理",
        )
    }

    private suspend fun querySystemGeocoderBounded(
        geocoder: Geocoder,
        query: String,
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
    ): List<Address> = withTimeoutOrNull(1_600) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocationName(
                        query,
                        8,
                        minLat,
                        minLon,
                        maxLat,
                        maxLon,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(results: MutableList<Address>) {
                                if (cont.isActive) cont.resume(results)
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(emptyList())
                            }
                        },
                    )
                }.onFailure {
                    if (cont.isActive) cont.resume(emptyList())
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                geocoder.getFromLocationName(query, 8, minLat, minLon, maxLat, maxLon).orEmpty()
            }.getOrDefault(emptyList())
        }
    }.orEmpty()

    private suspend fun querySystemGeocoderGlobal(
        geocoder: Geocoder,
        query: String,
    ): List<Address> = withTimeoutOrNull(1_600) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocationName(
                        query,
                        8,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(results: MutableList<Address>) {
                                if (cont.isActive) cont.resume(results)
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(emptyList())
                            }
                        },
                    )
                }.onFailure {
                    if (cont.isActive) cont.resume(emptyList())
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocationName(query, 8).orEmpty() }.getOrDefault(emptyList())
        }
    }.orEmpty()

    // --- China-Direct Online Free Fallbacks (Verified 200 OK without VPN) ---

    private suspend fun searchPhoton(query: String, biasCenter: GeoPoint?): List<GeocodedPlace> {
        val builder = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", "10")
        biasCenter?.toWgs84()?.let { c ->
            builder.addQueryParameter("lat", "%.5f".format(c.latitude))
            builder.addQueryParameter("lon", "%.5f".format(c.longitude))
            builder.addQueryParameter("location_bias_scale", "0.25")
        }
        val root = executeJsonObject(builder.build().toString())
        val features = root["features"]?.jsonArray ?: return emptyList()
        return features.mapNotNull { elem ->
            val obj = elem.jsonObject
            val coords = obj["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: return@mapNotNull null
            if (coords.size < 2) return@mapNotNull null
            val lon = coords[0].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
            val lat = coords[1].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
            val wgs = GeoPoint(lat, lon, CoordinateSystem.WGS84)
            if (!wgs.isValid) return@mapNotNull null

            val props = obj["properties"]?.jsonObject ?: return@mapNotNull null
            val name = props["name"]?.stringVal().orEmpty()
                .ifBlank { props["street"]?.stringVal().orEmpty() }
                .ifBlank { return@mapNotNull null }
            val state = props["state"]?.stringVal().orEmpty()
            val county = props["county"]?.stringVal().orEmpty()
            val city = props["city"]?.stringVal().orEmpty()
            val district = props["district"]?.stringVal().orEmpty()
            val street = props["street"]?.stringVal().orEmpty()
            val cleanAddr = listOf(state, county, city, district, street)
                .filter { it.isNotBlank() && it != name }
                .distinct()
                .joinToString(" · ")

            GeocodedPlace(
                name = name,
                address = cleanAddr,
                point = wgs,
                category = inferCategoryFromName(
                    name = name,
                    fallback = mapOsmCategory(
                        props["osm_key"]?.stringVal().orEmpty(),
                        props["osm_value"]?.stringVal().orEmpty(),
                    ),
                ),
                district = district.ifBlank { city.ifBlank { county } },
                distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, wgs) },
                source = "基础搜索",
            )
        }
    }

    private suspend fun reverseBigDataCloud(wgs: GeoPoint): GeocodedPlace? {
        val url = "https://api.bigdatacloud.net/data/reverse-geocode-client".toHttpUrl().newBuilder()
            .addQueryParameter("latitude", "%.6f".format(wgs.latitude))
            .addQueryParameter("longitude", "%.6f".format(wgs.longitude))
            .addQueryParameter("localityLanguage", "zh")
            .build()
        val root = executeJsonObject(url.toString())
        val province = root["principalSubdivision"]?.stringVal().orEmpty()
        val city = root["city"]?.stringVal().orEmpty()
        val locality = root["locality"]?.stringVal().orEmpty()
        val title = locality.ifBlank { city }.ifBlank { province }.ifBlank { return null }
        val cleanAddr = listOf(province, city, locality)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")
        return GeocodedPlace(
            name = title,
            address = cleanAddr,
            point = wgs,
            district = locality.ifBlank { city },
            source = "基础逆地理",
        )
    }

    // --- AMap Web Service REST API (GCJ-02 -> WGS-84, 100% China Direct) ---

    private suspend fun searchAmapInputTips(
        query: String,
        biasCenter: GeoPoint?,
        apiKey: String,
    ): List<GeocodedPlace> {
        val builder = "https://restapi.amap.com/v3/assistant/inputtips".toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey)
            .addQueryParameter("keywords", query)
            .addQueryParameter("datatype", "poi")
        biasCenter?.toGcj02()?.let { gcj ->
            builder.addQueryParameter("location", "${"%.6f".format(gcj.longitude)},${"%.6f".format(gcj.latitude)}")
        }

        val root = executeJsonObject(builder.build().toString())
        if (root["status"]?.stringVal() != "1") return emptyList()
        val tips = root["tips"]?.jsonArray ?: return emptyList()
        return tips.mapNotNull { elem ->
            val obj = elem.jsonObject
            val wgs = parseAmapLocation(obj["location"]?.stringVal().orEmpty()) ?: return@mapNotNull null
            val name = obj["name"]?.stringVal().orEmpty().ifBlank { return@mapNotNull null }
            val district = obj["district"]?.stringVal().orEmpty()
            val addr = obj["address"]?.stringVal().orEmpty()
            val fullAddr = listOf(district, addr).filter { it.isNotBlank() }.joinToString(" · ")
            GeocodedPlace(
                name = name,
                address = fullAddr,
                point = wgs,
                district = district,
                category = inferCategoryFromName(name, "地点"),
                distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, wgs) },
                source = "高德",
            )
        }
    }

    private suspend fun searchAmapText(
        query: String,
        biasCenter: GeoPoint?,
        apiKey: String,
    ): List<GeocodedPlace> {
        val builder = "https://restapi.amap.com/v3/place/text".toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey)
            .addQueryParameter("keywords", query)
            .addQueryParameter("offset", "15")
            .addQueryParameter("page", "1")
            .addQueryParameter("extensions", "base")
        biasCenter?.toGcj02()?.let { gcj ->
            builder.addQueryParameter("location", "${"%.6f".format(gcj.longitude)},${"%.6f".format(gcj.latitude)}")
        }

        val root = executeJsonObject(builder.build().toString())
        if (root["status"]?.stringVal() != "1") return emptyList()
        val pois = root["pois"]?.jsonArray ?: return emptyList()
        return pois.mapNotNull { elem ->
            val obj = elem.jsonObject
            val wgs = parseAmapLocation(obj["location"]?.stringVal().orEmpty()) ?: return@mapNotNull null
            val name = obj["name"]?.stringVal().orEmpty().ifBlank { return@mapNotNull null }
            val city = obj["cityname"]?.stringVal().orEmpty()
            val ad = obj["adname"]?.stringVal().orEmpty()
            val addr = obj["address"]?.stringVal().orEmpty()
            val district = listOf(city, ad).filter { it.isNotBlank() }.distinct().joinToString("")
            val typeStr = obj["type"]?.stringVal().orEmpty()
            val category = typeStr.split(";").lastOrNull { it.isNotBlank() }.orEmpty()
            val fullAddr = listOf(district, addr).filter { it.isNotBlank() }.joinToString(" · ")
            GeocodedPlace(
                name = name,
                address = fullAddr,
                point = wgs,
                category = category,
                district = district,
                distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, wgs) },
                source = "高德",
            )
        }
    }

    private suspend fun reverseAmap(wgs: GeoPoint, apiKey: String): GeocodedPlace? {
        val gcj = wgs.toGcj02()
        val url = "https://restapi.amap.com/v3/geocode/regeo".toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey)
            .addQueryParameter("location", "${"%.6f".format(gcj.longitude)},${"%.6f".format(gcj.latitude)}")
            .addQueryParameter("extensions", "all")
            .addQueryParameter("radius", "300")
            .build()
        val root = executeJsonObject(url.toString())
        if (root["status"]?.stringVal() != "1") return null
        val regeo = root["regeocode"]?.jsonObject ?: return null
        val formatted = regeo["formatted_address"]?.stringVal().orEmpty()
        val comp = regeo["addressComponent"]?.jsonObject
        val district = listOf(
            comp?.get("city")?.stringVal().orEmpty(),
            comp?.get("district")?.stringVal().orEmpty(),
        ).filter { it.isNotBlank() }.distinct().joinToString("")

        val topPoiName = regeo["pois"]?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("name")
            ?.stringVal()
            .orEmpty()

        val title = topPoiName.ifBlank {
            comp?.get("township")?.stringVal().orEmpty().ifBlank { formatted }
        }.ifBlank { return null }

        return GeocodedPlace(
            name = title,
            address = formatted.ifBlank { district },
            point = wgs,
            district = district,
            source = "高德",
        )
    }

    // --- Tianditu Official REST API (WGS-84, 100% China Direct) ---

    private suspend fun searchTianditu(
        query: String,
        biasCenter: GeoPoint?,
        token: String,
    ): List<GeocodedPlace> {
        val c = biasCenter?.toWgs84() ?: GeoPoint.DEFAULT_BEIJING
        val mapBound = "${c.longitude - 1.5},${c.latitude - 1.5},${c.longitude + 1.5},${c.latitude + 1.5}"
        val postStr = """{"keyWord":"${query.replace("\"", "")}","level":12,"mapBound":"$mapBound","queryType":1,"start":0,"count":12}"""
        val url = "https://api.tianditu.gov.cn/v2/search".toHttpUrl().newBuilder()
            .addQueryParameter("type", "query")
            .addQueryParameter("postStr", postStr)
            .addQueryParameter("tk", token)
            .build()
        val root = executeJsonObject(url.toString())
        val pois = root["pois"]?.jsonArray ?: return emptyList()
        return pois.mapNotNull { elem ->
            val obj = elem.jsonObject
            val lonlat = obj["lonlat"]?.stringVal().orEmpty().split(",")
            if (lonlat.size < 2) return@mapNotNull null
            val lon = lonlat[0].trim().toDoubleOrNull() ?: return@mapNotNull null
            val lat = lonlat[1].trim().toDoubleOrNull() ?: return@mapNotNull null
            val wgs = GeoPoint(lat, lon, CoordinateSystem.WGS84)
            val name = obj["name"]?.stringVal().orEmpty().ifBlank { return@mapNotNull null }
            val addr = obj["address"]?.stringVal().orEmpty()
            val district = obj["county"]?.stringVal().orEmpty()
            GeocodedPlace(
                name = name,
                address = listOf(district, addr).filter { it.isNotBlank() }.joinToString(" · "),
                point = wgs,
                district = district,
                category = obj["typeName"]?.stringVal().orEmpty(),
                distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, wgs) },
                source = "天地图",
            )
        }
    }

    private suspend fun reverseTianditu(wgs: GeoPoint, token: String): GeocodedPlace? {
        val postStr = """{"lon":${wgs.longitude},"lat":${wgs.latitude},"ver":1}"""
        val url = "https://api.tianditu.gov.cn/geocoder".toHttpUrl().newBuilder()
            .addQueryParameter("type", "geocode")
            .addQueryParameter("postStr", postStr)
            .addQueryParameter("tk", token)
            .build()
        val root = executeJsonObject(url.toString())
        val result = root["result"]?.jsonObject ?: return null
        val formatted = result["formatted_address"]?.stringVal().orEmpty()
        val comp = result["addressComponent"]?.jsonObject
        val poi = comp?.get("poi")?.stringVal().orEmpty()
        val title = poi.ifBlank { formatted }.ifBlank { return null }
        return GeocodedPlace(
            name = title,
            address = formatted,
            point = wgs,
            district = comp?.get("county")?.stringVal().orEmpty(),
            source = "天地图",
        )
    }

    // --- International Boost Engines (Fast-Capped Parallel) ---

    private suspend fun searchNominatim(
        query: String,
        biasCenter: GeoPoint?,
        bounded: Boolean,
    ): List<GeocodedPlace> {
        val builder = "https://nominatim.openstreetmap.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("limit", "10")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("accept-language", "zh-CN")

        biasCenter?.toWgs84()?.let { c ->
            val span = if (bounded) 0.30 else 1.2
            val box = "${c.longitude - span},${c.latitude + span},${c.longitude + span},${c.latitude - span}"
            builder.addQueryParameter("viewbox", box)
            if (bounded) {
                builder.addQueryParameter("bounded", "1")
            }
        }

        val body = executeString(builder.build().toString())
        val items = json.parseToJsonElement(body).jsonArray
        return items.mapNotNull { elem ->
            val obj = elem.jsonObject
            val lat = obj["lat"]?.stringVal()?.toDoubleOrNull() ?: return@mapNotNull null
            val lon = obj["lon"]?.stringVal()?.toDoubleOrNull() ?: return@mapNotNull null
            val wgs = GeoPoint(lat, lon, CoordinateSystem.WGS84)
            val addrObj = obj["address"]?.jsonObject
            val display = obj["display_name"]?.stringVal().orEmpty()
            val name = obj["name"]?.stringVal().orEmpty()
                .ifBlank { display.substringBefore(",").trim() }
                .ifBlank { return@mapNotNull null }

            val city = addrObj?.get("city")?.stringVal().orEmpty()
                .ifBlank { addrObj?.get("state")?.stringVal().orEmpty() }
            val district = addrObj?.get("city_district")?.stringVal().orEmpty()
                .ifBlank { addrObj?.get("county")?.stringVal().orEmpty() }
                .ifBlank { addrObj?.get("suburb")?.stringVal().orEmpty() }
            val road = addrObj?.get("road")?.stringVal().orEmpty()
            val cleanAddr = listOf(city, district, road)
                .filter { it.isNotBlank() && it != name }
                .distinct()
                .joinToString(" · ")
                .ifBlank { display }

            GeocodedPlace(
                name = name,
                address = cleanAddr,
                point = wgs,
                category = inferCategoryFromName(
                    name = name,
                    fallback = mapOsmCategory(
                        obj["category"]?.stringVal().orEmpty(),
                        obj["type"]?.stringVal().orEmpty(),
                    ),
                ),
                district = district.ifBlank { city },
                distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, wgs) },
                source = "OSM",
            )
        }
    }

    private suspend fun searchArcGis(query: String, biasCenter: GeoPoint?): List<GeocodedPlace> {
        val c = biasCenter?.toWgs84()
        val directUrl = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/findAddressCandidates".toHttpUrl().newBuilder()
            .addQueryParameter("SingleLine", query)
            .addQueryParameter("outFields", "PlaceName,Place_addr,Type,City,Subregion")
            .addQueryParameter("maxLocations", "6")
            .addQueryParameter("langCode", "ZH")
            .addQueryParameter("f", "pjson")
            .apply {
                if (c != null) {
                    addQueryParameter("location", "${"%.5f".format(c.longitude)},${"%.5f".format(c.latitude)}")
                }
            }
            .build()
        return parseArcGisCandidates(executeJsonObject(directUrl.toString()), biasCenter)
    }

    private fun parseArcGisCandidates(root: JsonObject, biasCenter: GeoPoint?): List<GeocodedPlace> {
        val arr = root["candidates"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem.jsonObject
            val loc = obj["location"]?.jsonObject ?: return@mapNotNull null
            val lat = loc["y"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val lon = loc["x"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val wgs = GeoPoint(lat, lon, CoordinateSystem.WGS84)
            if (!wgs.isValid) return@mapNotNull null
            val attrs = obj["attributes"]?.jsonObject
            val addr = obj["address"]?.stringVal().orEmpty()
            val placeName = attrs?.get("PlaceName")?.stringVal().orEmpty().ifBlank { addr }
            if (placeName.isBlank()) return@mapNotNull null
            val placeAddr = attrs?.get("Place_addr")?.stringVal().orEmpty()
            val city = attrs?.get("City")?.stringVal().orEmpty()
            val sub = attrs?.get("Subregion")?.stringVal().orEmpty()
            val cleanAddr = placeAddr.ifBlank {
                listOf(city, sub, addr).filter { it.isNotBlank() && it != placeName }.distinct().joinToString(" · ")
            }
            GeocodedPlace(
                name = placeName,
                address = cleanAddr,
                point = wgs,
                category = inferCategoryFromName(placeName, mapArcGisCategory(attrs?.get("Type")?.stringVal().orEmpty())),
                district = sub.ifBlank { city },
                distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, wgs) },
                source = "基础搜索",
            )
        }
    }

    private suspend fun reverseNominatim(wgs: GeoPoint): GeocodedPlace? {
        val url = "https://nominatim.openstreetmap.org/reverse".toHttpUrl().newBuilder()
            .addQueryParameter("lat", wgs.latitude.toString())
            .addQueryParameter("lon", wgs.longitude.toString())
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("zoom", "16")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("accept-language", "zh-CN")
            .build()
        val root = executeJsonObject(url.toString())
        val display = root["display_name"]?.stringVal().orEmpty()
        val addrObj = root["address"]?.jsonObject
        val road = addrObj?.get("road")?.stringVal().orEmpty()
        val suburb = addrObj?.get("suburb")?.stringVal().orEmpty()
            .ifBlank { addrObj?.get("city_district")?.stringVal().orEmpty() }
        val city = addrObj?.get("city")?.stringVal().orEmpty()
            .ifBlank { addrObj?.get("state")?.stringVal().orEmpty() }
        val name = root["name"]?.stringVal().orEmpty()
            .ifBlank { road }
            .ifBlank { display.substringBefore(",").trim() }
            .ifBlank { return null }
        val cleanAddr = listOf(city, suburb, road).filter { it.isNotBlank() }.distinct().joinToString(" · ")
            .ifBlank { display }
        return GeocodedPlace(
            name = name,
            address = cleanAddr,
            point = wgs,
            district = suburb.ifBlank { city },
            source = "基础逆地理",
        )
    }

    private fun deduplicateAndRank(
        items: List<GeocodedPlace>,
        query: String,
        biasCenter: GeoPoint?,
    ): List<GeocodedPlace> {
        val qLower = query.trim().lowercase()
        fun matchRank(name: String): Int {
            val n = name.lowercase()
            return when {
                n == qLower -> 0
                n.startsWith(qLower) -> 1
                qLower in n -> 2
                else -> 3
            }
        }
        val sorted = items.sortedWith(
            compareBy<GeocodedPlace> { matchRank(it.name) }
                .thenBy { if (biasCenter != null) (it.distanceMeters ?: Double.MAX_VALUE) else 0.0 }
        )
        val result = mutableListOf<GeocodedPlace>()
        for (candidate in sorted) {
            val isDup = result.any { existing ->
                existing.name.equals(candidate.name, ignoreCase = true) &&
                    CoordinateConverter.distanceMeters(existing.point, candidate.point) < 120.0
            }
            if (!isDup) {
                result += candidate
            }
        }
        return result
    }

    private fun parseAmapLocation(locStr: String): GeoPoint? {
        val parts = locStr.split(",")
        if (parts.size != 2) return null
        val lon = parts[0].trim().toDoubleOrNull() ?: return null
        val lat = parts[1].trim().toDoubleOrNull() ?: return null
        val gcj = GeoPoint(lat, lon, CoordinateSystem.GCJ02)
        return gcj.takeIf { it.isValid }?.toWgs84()
    }

    private fun inferCategoryFromName(name: String, fallback: String): String {
        return when {
            "地铁" in name -> "地铁站"
            "火车站" in name || "高铁" in name -> "火车站"
            "机场" in name -> "机场"
            "公园" in name -> "公园"
            "医院" in name -> "医院"
            "广场" in name || "商场" in name || "购物" in name -> "商场"
            "大学" in name || "学院" in name -> "院校"
            else -> fallback
        }
    }

    private fun mapOsmCategory(key: String, value: String): String {
        return when {
            value in setOf("station", "subway_entrance", "halt", "tram_stop") -> "地铁/车站"
            value in setOf("mall", "supermarket", "department_store") -> "商场"
            value in setOf("park", "garden", "nature_reserve") -> "公园"
            value in setOf("hospital", "clinic") -> "医疗"
            value in setOf("university", "school", "college") -> "院校"
            value in setOf("hotel", "hostel") -> "酒店"
            value in setOf("restaurant", "cafe", "fast_food") -> "餐饮"
            key == "highway" -> "道路"
            key == "place" -> "地名"
            else -> ""
        }
    }

    private fun mapArcGisCategory(type: String): String {
        val t = type.lowercase()
        return when {
            "metro" in t || "subway" in t -> "地铁站"
            "train" in t || "rail" in t -> "火车站"
            "mall" in t || "shop" in t -> "商场"
            "hospital" in t || "medical" in t -> "医院"
            "university" in t || "college" in t || "school" in t -> "院校"
            "park" in t -> "公园"
            "hotel" in t -> "酒店"
            else -> ""
        }
    }

    private suspend fun executeJsonObject(url: String): JsonObject {
        val body = executeString(url)
        return json.parseToJsonElement(body).jsonObject
    }

    private suspend fun executeString(url: String): String = suspendCancellableCoroutine { cont ->
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Levior-Android/1.0 (https://github.com/levior-geo/levior)")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .build()
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        if (cont.isActive) cont.resumeWith(Result.failure(IOException("HTTP ${resp.code}")))
                        return
                    }
                    val body = runCatching { resp.body.string() }.getOrElse { err ->
                        if (cont.isActive) cont.resumeWith(Result.failure(err))
                        return
                    }
                    if (cont.isActive) cont.resume(body)
                }
            }
        })
    }

    private fun JsonElement.stringVal(): String? {
        val prim = this as? JsonPrimitive ?: return null
        return prim.contentOrNull
    }
}
