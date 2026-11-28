package app.levior.core.location

import app.levior.core.model.CoordinateConverter
import app.levior.core.model.GeoPoint
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Generates subtle, natural-looking circular Gaussian micro-drift around an anchor point
 * without cumulative random-walk runaway.
 */
class DriftGenerator(
    private val random: Random = Random.Default,
) {
    fun applyMicroDrift(anchor: GeoPoint, maxRadiusMeters: Double): GeoPoint {
        if (maxRadiusMeters <= 0.05) return anchor.toWgs84()
        val u1 = random.nextDouble().coerceIn(1e-7, 1.0)
        val u2 = random.nextDouble()
        val gaussian = sqrt(-2.0 * ln(u1)) * cos(2.0 * Math.PI * u2)
        val radius = (kotlin.math.abs(gaussian) * (maxRadiusMeters / 2.2)).coerceAtMost(maxRadiusMeters)
        val bearing = random.nextDouble(0.0, 360.0)
        return CoordinateConverter.stepByVector(anchor.toWgs84(), bearing, radius)
    }
}
