package app.levior.core.model

import java.util.Locale

/**
 * Pure Kotlin GPX 1.1 parser & encoder (supports <trkpt>, <rtept>, and <wpt>).
 * Produces canonical WGS-84 SimulatedRoute objects with zero Android XML dependency.
 */
object GpxCodec {

    private val nameTagRegex = Regex("""<name>(?:<!\[CDATA\[)?([^<\]]+)(?:\]\]>)?</name>""", RegexOption.IGNORE_CASE)
    private val pointTagRegex = Regex(
        """<(trkpt|rtept|wpt)\b[^>]*?\blat\s*=\s*["']([+-]?\d{1,3}(?:\.\d+)?)["'][^>]*?\blon\s*=\s*["']([+-]?\d{1,3}(?:\.\d+)?)["'][^>]*?>""",
        RegexOption.IGNORE_CASE,
    )
    private val pointTagSwappedRegex = Regex(
        """<(trkpt|rtept|wpt)\b[^>]*?\blon\s*=\s*["']([+-]?\d{1,3}(?:\.\d+)?)["'][^>]*?\blat\s*=\s*["']([+-]?\d{1,3}(?:\.\d+)?)["'][^>]*?>""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(xml: String, fallbackName: String = "GPX 轨迹"): SimulatedRoute? {
        if (xml.isBlank()) return null

        val extractedName = nameTagRegex.find(xml)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() } ?: fallbackName

        val rawPoints = mutableListOf<Pair<Int, GeoPoint>>()
        pointTagRegex.findAll(xml).forEach { m ->
            val lat = m.groupValues[2].toDoubleOrNull() ?: return@forEach
            val lon = m.groupValues[3].toDoubleOrNull() ?: return@forEach
            val pt = GeoPoint(lat, lon, CoordinateSystem.WGS84)
            if (pt.isValid) rawPoints += m.range.first to pt
        }
        if (rawPoints.isEmpty()) {
            pointTagSwappedRegex.findAll(xml).forEach { m ->
                val lon = m.groupValues[2].toDoubleOrNull() ?: return@forEach
                val lat = m.groupValues[3].toDoubleOrNull() ?: return@forEach
                val pt = GeoPoint(lat, lon, CoordinateSystem.WGS84)
                if (pt.isValid) rawPoints += m.range.first to pt
            }
        }
        if (rawPoints.size < 2) return null

        val ordered = rawPoints.sortedBy { it.first }.map { it.second }
        val deduped = ArrayList<GeoPoint>(ordered.size)
        for (pt in ordered) {
            val prev = deduped.lastOrNull()
            if (prev == null || CoordinateConverter.distanceMeters(prev, pt) >= 0.5) {
                deduped.add(pt)
            }
        }
        if (deduped.size < 2) return null

        return SimulatedRoute(
            name = extractedName,
            waypoints = deduped,
            totalDistanceMeters = RouteInterpolator.computeTotalDistance(deduped),
            source = "GPX 导入",
        )
    }

    fun encode(route: SimulatedRoute): String {
        val safeName = route.name
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="Levior" xmlns="http://www.topografix.com/GPX/1/1">""")
            appendLine("  <trk>")
            appendLine("    <name>$safeName</name>")
            appendLine("    <trkseg>")
            route.waypoints.forEach { raw ->
                val p = raw.toWgs84()
                val latStr = String.format(Locale.US, "%.6f", p.latitude)
                val lonStr = String.format(Locale.US, "%.6f", p.longitude)
                appendLine("""      <trkpt lat="$latStr" lon="$lonStr" />""")
            }
            appendLine("    </trkseg>")
            appendLine("  </trk>")
            appendLine("</gpx>")
        }
    }
}
