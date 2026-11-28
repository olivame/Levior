package app.levior.core.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin geodetic coordinate conversions (WGS-84 / GCJ-02 / BD-09)
 * and spherical navigation calculations.
 */
object CoordinateConverter {
    private const val EARTH_RADIUS_METERS = 6_378_137.0
    private const val KRASOVSKY_A = 6_378_245.0
    private const val KRASOVSKY_EE = 0.00669342162296594323
    private const val X_PI = PI * 3000.0 / 180.0

    fun convert(point: GeoPoint, target: CoordinateSystem): GeoPoint {
        if (point.system == target) return point
        val wgs = when (point.system) {
            CoordinateSystem.WGS84 -> point
            CoordinateSystem.GCJ02 -> gcj02ToWgs84Exact(point.latitude, point.longitude)
            CoordinateSystem.BD09 -> {
                val gcj = bd09ToGcj02(point.latitude, point.longitude)
                gcj02ToWgs84Exact(gcj.latitude, gcj.longitude)
            }
        }
        return when (target) {
            CoordinateSystem.WGS84 -> wgs
            CoordinateSystem.GCJ02 -> wgs84ToGcj02(wgs.latitude, wgs.longitude)
            CoordinateSystem.BD09 -> {
                val gcj = wgs84ToGcj02(wgs.latitude, wgs.longitude)
                gcj02ToBd09(gcj.latitude, gcj.longitude)
            }
        }
    }

    fun isOutsideChina(lat: Double, lon: Double): Boolean {
        return lon < 72.004 || lon > 137.8347 || lat < 0.8293 || lat > 55.8271
    }

    fun wgs84ToGcj02(lat: Double, lon: Double): GeoPoint {
        if (isOutsideChina(lat, lon)) {
            return GeoPoint(lat, lon, CoordinateSystem.GCJ02)
        }
        val (dLat, dLon) = delta(lat, lon)
        return GeoPoint(lat + dLat, lon + dLon, CoordinateSystem.GCJ02)
    }

    /**
     * Iterative inversion of GCJ-02 to WGS-84, achieving sub-decimeter accuracy.
     */
    fun gcj02ToWgs84Exact(gcjLat: Double, gcjLon: Double): GeoPoint {
        if (isOutsideChina(gcjLat, gcjLon)) {
            return GeoPoint(gcjLat, gcjLon, CoordinateSystem.WGS84)
        }
        var initDelta = 0.01
        val threshold = 1e-9
        var dLat = initDelta
        var dLon = initDelta
        var mLat = gcjLat - dLat
        var mLon = gcjLon - dLon
        var pLat = gcjLat + dLat
        var pLon = gcjLon + dLon
        var wgsLat = gcjLat
        var wgsLon = gcjLon

        for (i in 0 until 30) {
            wgsLat = (mLat + pLat) / 2.0
            wgsLon = (mLon + pLon) / 2.0
            val projected = wgs84ToGcj02(wgsLat, wgsLon)
            dLat = projected.latitude - gcjLat
            dLon = projected.longitude - gcjLon
            if (abs(dLat) < threshold && abs(dLon) < threshold) {
                break
            }
            if (dLat > 0) pLat = wgsLat else mLat = wgsLat
            if (dLon > 0) pLon = wgsLon else mLon = wgsLon
        }
        return GeoPoint(wgsLat, wgsLon, CoordinateSystem.WGS84)
    }

    fun gcj02ToBd09(gcjLat: Double, gcjLon: Double): GeoPoint {
        val z = sqrt(gcjLon * gcjLon + gcjLat * gcjLat) + 0.00002 * sin(gcjLat * X_PI)
        val theta = atan2(gcjLat, gcjLon) + 0.000003 * cos(gcjLon * X_PI)
        val bdLon = z * cos(theta) + 0.0065
        val bdLat = z * sin(theta) + 0.006
        return GeoPoint(bdLat, bdLon, CoordinateSystem.BD09)
    }

    fun bd09ToGcj02(bdLat: Double, bdLon: Double): GeoPoint {
        val x = bdLon - 0.0065
        val y = bdLat - 0.006
        val z = sqrt(x * x + y * y) - 0.00002 * sin(y * X_PI)
        val theta = atan2(y, x) - 0.000003 * cos(x * X_PI)
        val gcjLon = z * cos(theta)
        val gcjLat = z * sin(theta)
        return GeoPoint(gcjLat, gcjLon, CoordinateSystem.GCJ02)
    }

    fun distanceMeters(from: GeoPoint, to: GeoPoint): Double {
        val a = from.toWgs84()
        val b = to.toWgs84()
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(h), sqrt(1 - h))
        return EARTH_RADIUS_METERS * c
    }

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Float {
        val a = from.toWgs84()
        val b = to.toWgs84()
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg + 360.0) % 360.0).toFloat()
    }

    /**
     * Moves a WGS-84 coordinate along a clockwise bearing from true north (0..360 deg).
     */
    fun stepByVector(
        origin: GeoPoint,
        bearingDegrees: Double,
        distanceMeters: Double,
    ): GeoPoint {
        val start = origin.toWgs84()
        if (distanceMeters == 0.0) return start
        val angularDistance = distanceMeters / EARTH_RADIUS_METERS
        val bearingRad = Math.toRadians(bearingDegrees)
        val lat1 = Math.toRadians(start.latitude)
        val lon1 = Math.toRadians(start.longitude)

        val lat2 = asin(
            sin(lat1) * cos(angularDistance) +
                cos(lat1) * sin(angularDistance) * cos(bearingRad)
        )
        val lon2 = lon1 + atan2(
            sin(bearingRad) * sin(angularDistance) * cos(lat1),
            cos(angularDistance) - sin(lat1) * sin(lat2)
        )

        val normalizedLon = ((Math.toDegrees(lon2) + 540.0) % 360.0) - 180.0
        return GeoPoint(
            latitude = Math.toDegrees(lat2).coerceIn(-89.999999, 89.999999),
            longitude = normalizedLon,
            system = CoordinateSystem.WGS84,
        )
    }

    private fun delta(lat: Double, lon: Double): Pair<Double, Double> {
        val x = lon - 105.0
        val y = lat - 35.0
        var dLat = transformLat(x, y)
        var dLon = transformLon(x, y)
        val radLat = lat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - KRASOVSKY_EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / ((KRASOVSKY_A * (1 - KRASOVSKY_EE)) / (magic * sqrtMagic) * PI)
        dLon = (dLon * 180.0) / (KRASOVSKY_A / sqrtMagic * cos(radLat) * PI)
        return dLat to dLon
    }

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }
}
