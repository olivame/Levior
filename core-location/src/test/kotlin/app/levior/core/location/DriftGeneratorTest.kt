package app.levior.core.location

import app.levior.core.model.CoordinateConverter
import app.levior.core.model.GeoPoint
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DriftGeneratorTest {

    @Test
    fun `micro drift stays bounded within configured radius`() {
        val generator = DriftGenerator(Random(42))
        val anchor = GeoPoint(39.9042, 116.4074)
        val maxRadius = 3.0

        repeat(200) {
            val drifted = generator.applyMicroDrift(anchor, maxRadius)
            val dist = CoordinateConverter.distanceMeters(anchor, drifted)
            assertTrue("Drift exceeded radius: $dist > $maxRadius", dist <= maxRadius + 0.05)
        }
    }
}
