package app.levior.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordinateConverterTest {

    @Test
    fun `wgs84 to gcj02 and back stays within half a meter in China`() {
        val beijingWgs = GeoPoint(39.904200, 116.407400, CoordinateSystem.WGS84)
        val gcj = beijingWgs.toGcj02()
        val roundTrip = gcj.toWgs84()

        val errorMeters = CoordinateConverter.distanceMeters(beijingWgs, roundTrip)
        assertTrue("Expected < 0.5m error, got $errorMeters m", errorMeters < 0.5)
    }

    @Test
    fun `wgs84 to bd09 and back stays within half a meter in China`() {
        val shanghaiWgs = GeoPoint(31.230416, 121.473701, CoordinateSystem.WGS84)
        val bd = shanghaiWgs.toBd09()
        val roundTrip = bd.toWgs84()

        val errorMeters = CoordinateConverter.distanceMeters(shanghaiWgs, roundTrip)
        assertTrue("Expected < 0.5m error, got $errorMeters m", errorMeters < 0.5)
    }

    @Test
    fun `outside China wgs84 and gcj02 remain identical`() {
        val tokyo = GeoPoint(35.6762, 139.6503, CoordinateSystem.WGS84)
        val gcj = tokyo.toGcj02()
        assertEquals(tokyo.latitude, gcj.latitude, 1e-9)
        assertEquals(tokyo.longitude, gcj.longitude, 1e-9)
    }

    @Test
    fun `stepByVector moves accurately north and calculates bearing`() {
        val origin = GeoPoint(39.9042, 116.4074, CoordinateSystem.WGS84)
        val stepped = CoordinateConverter.stepByVector(origin, bearingDegrees = 0.0, distanceMeters = 100.0)
        val dist = CoordinateConverter.distanceMeters(origin, stepped)
        val bearing = CoordinateConverter.bearingDegrees(origin, stepped)

        assertEquals(100.0, dist, 0.5)
        assertTrue("Expected bearing near 0, got $bearing", bearing < 0.5f || bearing > 359.5f)
    }

    @Test
    fun `CoordinateParser parses decimal, directional, swapped, and shared map link inputs`() {
        val simple = CoordinateParser.parse("39.9042, 116.4074")
        assertNotNull(simple)
        assertEquals(39.9042, simple!!.latitude, 1e-6)
        assertEquals(116.4074, simple.longitude, 1e-6)

        val swapped = CoordinateParser.parse("116.4074, 39.9042")
        assertNotNull(swapped)
        assertEquals(39.9042, swapped!!.latitude, 1e-6)
        assertEquals(116.4074, swapped.longitude, 1e-6)

        val hemi = CoordinateParser.parse("33.8688°S, 151.2093°E")
        assertNotNull(hemi)
        assertEquals(-33.8688, hemi!!.latitude, 1e-6)
        assertEquals(151.2093, hemi.longitude, 1e-6)

        val fromUrl = CoordinateParser.parse("https://maps.example.com/@31.230416,121.473701,15z")
        assertNotNull(fromUrl)
        assertEquals(31.230416, fromUrl!!.latitude, 1e-6)
        assertEquals(121.473701, fromUrl.longitude, 1e-6)

        val fromAmapParam = CoordinateParser.parse("https://uri.amap.com/marker?location=116.455123,39.937456")
        assertNotNull(fromAmapParam)
        assertEquals(39.937456, fromAmapParam!!.latitude, 1e-6)
        assertEquals(116.455123, fromAmapParam.longitude, 1e-6)

        assertNull(CoordinateParser.parse("北京三里屯"))
    }
}
