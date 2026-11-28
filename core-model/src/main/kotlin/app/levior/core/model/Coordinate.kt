package app.levior.core.model

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs

@Serializable
enum class CoordinateSystem(val code: String, val displayLabel: String) {
    WGS84("WGS-84", "WGS-84 (GPS)"),
    GCJ02("GCJ-02", "GCJ-02 (火星)"),
    BD09("BD-09", "BD-09 (百度)"),
}

@Serializable
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val system: CoordinateSystem = CoordinateSystem.WGS84,
) {
    val isValid: Boolean
        get() = latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0

    fun toWgs84(): GeoPoint = CoordinateConverter.convert(this, CoordinateSystem.WGS84)
    fun toGcj02(): GeoPoint = CoordinateConverter.convert(this, CoordinateSystem.GCJ02)
    fun toBd09(): GeoPoint = CoordinateConverter.convert(this, CoordinateSystem.BD09)
    fun toSystem(target: CoordinateSystem): GeoPoint = CoordinateConverter.convert(this, target)

    fun formatTabular(decimals: Int = 6): String {
        val pattern = "%.${decimals}f"
        return "${String.format(Locale.US, pattern, latitude)}, ${String.format(Locale.US, pattern, longitude)}"
    }

    fun formatLatitude(decimals: Int = 6): String {
        val hemi = if (latitude >= 0) "N" else "S"
        return "${String.format(Locale.US, "%.${decimals}f", abs(latitude))}° $hemi"
    }

    fun formatLongitude(decimals: Int = 6): String {
        val hemi = if (longitude >= 0) "E" else "W"
        return "${String.format(Locale.US, "%.${decimals}f", abs(longitude))}° $hemi"
    }

    companion object {
        val DEFAULT_BEIJING = GeoPoint(39.904200, 116.407400, CoordinateSystem.WGS84)
    }
}

object CoordinateParser {
    private val decimalPairRegex = Regex(
        """^\s*([+-]?\d{1,3}(?:\.\d+)?)\s*°?\s*([NnSs])?\s*[,，\s;/|]+\s*([+-]?\d{1,3}(?:\.\d+)?)\s*°?\s*([EeWw])?\s*$"""
    )

    private val swappedPairRegex = Regex(
        """^\s*([+-]?\d{1,3}(?:\.\d+)?)\s*°?\s*([EeWw])\s*[,，\s;/|]+\s*([+-]?\d{1,3}(?:\.\d+)?)\s*°?\s*([NnSs])\s*$"""
    )

    private val embeddedCoordRegex = Regex(
        """(?:@|q=|ll=|center=|location=|coord=)([+-]?\d{1,3}\.\d{3,})[,，\s]+([+-]?\d{1,3}\.\d{3,})"""
    )

    /**
     * Parses common decimal coordinate strings as well as coordinates embedded in
     * shared map URLs (e.g., "@39.9042,116.4074", "q=39.9042,116.4074", "location=116.4074,39.9042").
     */
    fun parse(
        input: String,
        system: CoordinateSystem = CoordinateSystem.WGS84,
    ): GeoPoint? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        swappedPairRegex.matchEntire(trimmed)?.let { match ->
            val rawLon = match.groupValues[1].toDoubleOrNull() ?: return null
            val lonSign = if (match.groupValues[2].equals("W", ignoreCase = true)) -1.0 else 1.0
            val rawLat = match.groupValues[3].toDoubleOrNull() ?: return null
            val latSign = if (match.groupValues[4].equals("S", ignoreCase = true)) -1.0 else 1.0
            val point = GeoPoint(abs(rawLat) * latSign, abs(rawLon) * lonSign, system)
            return point.takeIf { it.isValid }
        }

        decimalPairRegex.matchEntire(trimmed)?.let { match ->
            val first = match.groupValues[1].toDoubleOrNull() ?: return null
            val firstHemi = match.groupValues[2]
            val second = match.groupValues[3].toDoubleOrNull() ?: return null
            val secondHemi = match.groupValues[4]

            val hasExplicitHemi = firstHemi.isNotEmpty() || secondHemi.isNotEmpty()
            val (lat, lon) = if (!hasExplicitHemi && abs(first) > 90.0 && abs(first) <= 180.0 && abs(second) <= 90.0) {
                second to first
            } else {
                val signedLat = if (firstHemi.equals("S", ignoreCase = true)) -abs(first) else first
                val signedLon = if (secondHemi.equals("W", ignoreCase = true)) -abs(second) else second
                signedLat to signedLon
            }
            val point = GeoPoint(lat, lon, system)
            return point.takeIf { it.isValid }
        }

        embeddedCoordRegex.find(trimmed)?.let { match ->
            val first = match.groupValues[1].toDoubleOrNull() ?: return null
            val second = match.groupValues[2].toDoubleOrNull() ?: return null
            val (lat, lon) = if (abs(first) > 90.0 && abs(first) <= 180.0 && abs(second) <= 90.0) {
                second to first
            } else {
                first to second
            }
            val point = GeoPoint(lat, lon, system)
            return point.takeIf { it.isValid }
        }

        return null
    }
}
