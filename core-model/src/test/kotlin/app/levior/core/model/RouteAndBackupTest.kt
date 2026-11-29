package app.levior.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteAndBackupTest {

    @Test
    fun `route interpolator computes midpoint, bearing, elevation, and loop modes accurately`() {
        val p1 = GeoPoint(39.90872, 116.39748, CoordinateSystem.WGS84)
        val p2 = GeoPoint(39.91872, 116.39748, CoordinateSystem.WGS84) // due North (~1112m)
        val total = RouteInterpolator.computeTotalDistance(listOf(p1, p2))
        assertTrue(total in 1050.0..1150.0)

        val route = SimulatedRoute(
            name = "北京中轴线",
            waypoints = listOf(p1, p2),
            totalDistanceMeters = total,
            waypointElevations = listOf(44.0, 64.0),
        )
        val mid = RouteInterpolator.sampleAt(route, total / 2.0)
        assertEquals(39.91372, mid.point.latitude, 0.0005)
        assertEquals(116.39748, mid.point.longitude, 0.0005)
        assertEquals(54.0, mid.elevationMeters ?: 0.0, 0.2)
        assertTrue(mid.bearingDegrees < 2f || mid.bearingDegrees > 358f)

        // ONCE stops at end
        val onceEnd = RouteInterpolator.advance(RoutePlaybackState(route, loopMode = RouteLoopMode.ONCE), total + 50.0)
        assertTrue(onceEnd.isFinished)
        assertEquals(total, onceEnd.distanceTraveledMeters, 0.01)

        // LOOP wraps around
        val looped = RouteInterpolator.advance(RoutePlaybackState(route, loopMode = RouteLoopMode.LOOP), total + 100.0)
        assertFalse(looped.isFinished)
        assertEquals(100.0, looped.distanceTraveledMeters, 0.1)

        // PING_PONG reverses at end
        val bounced = RouteInterpolator.advance(RoutePlaybackState(route, loopMode = RouteLoopMode.PING_PONG), total + 100.0)
        assertFalse(bounced.isFinished)
        assertTrue(bounced.isReversing)
        assertEquals(total - 100.0, bounced.distanceTraveledMeters, 0.1)
    }

    @Test
    fun `gpx codec encodes and parses trackpoints with 3D elevation`() {
        val route = SimulatedRoute(
            name = "天安门至故宫",
            waypoints = listOf(
                GeoPoint(39.90872, 116.39748),
                GeoPoint(39.91250, 116.39730),
                GeoPoint(39.91634, 116.39715),
            ),
            totalDistanceMeters = 850.0,
            waypointElevations = listOf(45.2, 47.8, 51.0),
        )
        val xml = GpxCodec.encode(route)
        assertTrue(xml.contains("<ele>47.8</ele>"))
        val decoded = GpxCodec.parse(xml)
        assertNotNull(decoded)
        assertEquals("天安门至故宫", decoded!!.name)
        assertEquals(3, decoded.waypoints.size)
        assertEquals(3, decoded.waypointElevations.size)
        assertEquals(47.8, decoded.waypointElevations[1], 0.05)
    }

    @Test
    fun `compact route codec roundtrips points and elevations`() {
        val pts = listOf(GeoPoint(39.90872, 116.39748), GeoPoint(39.90919, 116.46184))
        val eles = listOf(46.5, 42.0)
        val encoded = RoutePointCompactCodec.encode(pts, eles)
        val (dPts, dEles) = RoutePointCompactCodec.decode(encoded)
        assertEquals(2, dPts.size)
        assertEquals(2, dEles.size)
        assertEquals(46.5, dEles[0], 0.05)
    }

    @Test
    fun `place backup codec roundtrips favorites with groups and pin state`() {
        val places = listOf(
            SavedPlace(name = "天安门", address = "北京市东城区", point = GeoPoint(39.90872, 116.39748), groupName = "北京", pinned = true),
            SavedPlace(name = "国贸 CBD", address = "北京市朝阳区", point = GeoPoint(39.90919, 116.46184), groupName = "商圈", pinned = false),
        )
        val encoded = PlaceBackupCodec.encode(places, nowEpochMs = 1700000000000L)
        val decoded = PlaceBackupCodec.decode(encoded).getOrThrow()
        assertEquals(2, decoded.size)
        assertEquals("天安门", decoded[0].name)
        assertEquals("北京", decoded[0].groupName)
        assertTrue(decoded[0].pinned)
        assertEquals("国贸 CBD", decoded[1].name)
        assertEquals("商圈", decoded[1].groupName)
    }
}
