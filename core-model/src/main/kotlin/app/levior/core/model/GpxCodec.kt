package app.levior.core.model

import java.util.Locale

/**
 * Pure Kotlin GPX 1.1 parser & encoder (supports <trkpt>, <rtept>, <wpt>, and optional <ele> elevation).
 * Produces canonical WGS-84 SimulatedRoute objects with zero Android XML dependency.
 */
object GpxCodec {

    private val nameTagRegex = Regex("""<name>(?:<!\[CDATA\[)?([^<\]]+)(?:\]\]>)?</name>""", RegexOption.IGNORE_CASE)
    private val pointBlockRegex = Regex(
        """<(trkpt|rtept|wpt)\b([^>]*?)(?:/>|>(.*?)</\1>)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val latAttrRegex = Regex("""\blat\s*=\s*["']([+-]?\d{1,3}(?:\.\d+)?)["']""", RegexOption.IGNORE_CASE)
    private val lonAttrRegex = Regex("""\blon\s*=\s*["']([+-]?\d{1,3}(?:\.\d+)?)["']""", RegexOption.IGNORE_CASE)
    private val eleTagRegex = Regex("""<ele>\s*([+-]?\d+(?:\.\d+)?)\s*</ele>""", RegexOption.IGNORE_CASE)

    fun parse(xml: String, fallbackName: String = "GPX 轨迹"): SimulatedRoute? {
        if (xml.isBlank()) return null

        val extractedName = nameTagRegex.find(xml)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() } ?: fallbackName

        val dedupedPts = ArrayList<GeoPoint>()
        val dedupedEles = ArrayList<Double>()
        var allHaveEle = true

        pointBlockRegex.findAll(xml).forEach { m ->
            val attrs = m.groupValues[2]
            val inner = m.groupValues.getOrNull(3).orEmpty()
            val lat = latAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return@forEach
            val lon = lonAttrRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return@forEach
            val pt = GeoPoint(lat, lon, CoordinateSystem.WGS84)
            if (!pt.isValid) return@forEach

            val prev = dedupedPts.lastOrNull()
            if (prev == null || CoordinateConverter.distanceMeters(prev, pt) >= 0.5) {
                dedupedPts.add(pt)
                val ele = eleTagRegex.find(inner)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                if (ele != null && ele.isFinite()) {
                    dedupedEles.add(ele)
                } else {
                    allHaveEle = false
                }
            }
        }

        if (dedupedPts.size < 2) return null

        return SimulatedRoute(
            name = extractedName,
            waypoints = dedupedPts,
            totalDistanceMeters = RouteInterpolator.computeTotalDistance(dedupedPts),
            source = "GPX 导入",
            waypointElevations = if (allHaveEle && dedupedEles.size == dedupedPts.size) dedupedEles else emptyList(),
        )
    }

    fun encode(route: SimulatedRoute): String {
        val safeName = route.name
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val hasEles = route.waypointElevations.size == route.waypoints.size
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="Levior" xmlns="http://www.topografix.com/GPX/1/1">""")
            appendLine("  <trk>")
            appendLine("    <name>$safeName</name>")
            appendLine("    <trkseg>")
            route.waypoints.forEachIndexed { idx, raw ->
                val p = raw.toWgs84()
                val latStr = String.format(Locale.US, "%.6f", p.latitude)
                val lonStr = String.format(Locale.US, "%.6f", p.longitude)
                val ele = if (hasEles) route.waypointElevations[idx].takeIf { it.isFinite() } else null
                if (ele != null) {
                    val eleStr = String.format(Locale.US, "%.1f", ele)
                    appendLine("""      <trkpt lat="$latStr" lon="$lonStr"><ele>$eleStr</ele></trkpt>""")
                } else {
                    appendLine("""      <trkpt lat="$latStr" lon="$lonStr" />""")
                }
            }
            appendLine("    </trkseg>")
            appendLine("  </trk>")
            appendLine("</gpx>")
        }
    }
}
