package app.levior.map.maplibre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLinkResolverTest {

    private val resolver = ShareLinkResolver()

    @Test
    fun `detects map share links and ignores normal chat text`() {
        assertTrue(resolver.looksLikeShareText("我在高德地图分享了一个位置：北京天安门 https://surl.amap.com/1a2b3c4d"))
        assertTrue(resolver.looksLikeShareText("https://j.map.baidu.com/ab/cdef"))
        assertTrue(resolver.looksLikeShareText("https://maps.app.goo.gl/xyz123"))
        assertTrue(resolver.looksLikeShareText("39.90872, 116.39748"))
        assertTrue(resolver.looksLikeShareText("geo:39.90872,116.39748?q=Tiananmen"))

        assertFalse(resolver.looksLikeShareText("晚上七点一起吃饭吗"))
        assertFalse(resolver.looksLikeShareText("https://github.com/olivame/Levior"))
        assertFalse(resolver.looksLikeShareText("123456"))
    }

    @Test
    fun `parses AMap wb share URL and converts GCJ02 to WGS84`() {
        val text = "我在高德地图分享了一个位置 https://wb.amap.com/?p=B000A83M61,39.90872,116.39748,%E5%A4%A9%E5%AE%89%E9%97%A8"
        val place = resolver.extractLocal(text, rawUrl = null)
        assertNotNull(place)
        assertEquals("天安门", place!!.name)
        assertEquals("高德分享", place.source)
        // GCJ-02 (39.90872, 116.39748) -> WGS-84 shifts slightly southwest (~600m)
        assertEquals(39.9073, place.point.latitude, 0.003)
        assertEquals(116.3912, place.point.longitude, 0.003)
    }

    @Test
    fun `parses AMap uri marker with lon-first position param`() {
        val url = "https://uri.amap.com/marker?position=116.46184,39.90919&name=%E5%9B%BD%E8%B4%B8CBD"
        val place = resolver.extractLocal(url, rawUrl = url)
        assertNotNull(place)
        assertEquals("国贸CBD", place!!.name)
        assertEquals(39.9078, place.point.latitude, 0.003)
        assertEquals(116.4556, place.point.longitude, 0.003)
    }

    @Test
    fun `parses Tencent map pointx and pointy share URL`() {
        val url = "https://map.qq.com/?type=marker&pointx=116.39748&pointy=39.90872&name=%E6%95%85%E5%AE%AB%E5%8D%9A%E7%89%A9%E9%99%A2"
        val place = resolver.extractLocal(url, rawUrl = url)
        assertNotNull(place)
        assertEquals("故宫博物院", place!!.name)
        assertEquals("腾讯分享", place.source)
        assertEquals(39.9073, place.point.latitude, 0.003)
    }

    @Test
    fun `parses Baidu latlng and BD09 Mercator share URLs`() {
        val latlngUrl = "https://api.map.baidu.com/marker?location=39.915119,116.403963&title=%E5%A4%A9%E5%AE%89%E9%97%A8"
        val p1 = resolver.extractLocal(latlngUrl, rawUrl = latlngUrl)
        assertNotNull(p1)
        assertEquals("天安门", p1!!.name)
        assertEquals("百度分享", p1.source)
        assertEquals(39.9075, p1.point.latitude, 0.005)
        assertEquals(116.3913, p1.point.longitude, 0.005)

        val mercatorUrl = "https://map.baidu.com/@12958160,4825907,16z?c=12958160,4825907"
        val p2 = resolver.extractLocal("百度地图分享：北京天安门 $mercatorUrl", rawUrl = mercatorUrl)
        assertNotNull(p2)
        assertEquals("百度分享", p2!!.source)
        assertTrue(p2.point.latitude in 39.5..40.5)
        assertTrue(p2.point.longitude in 116.0..117.0)
    }

    @Test
    fun `parses Google Maps exact pin over viewport and Apple Maps ll`() {
        val googleUrl = "https://www.google.com/maps/place/Forbidden+City/@39.9163,116.3972,17z/data=!3m1!4b1!4m6!3m5!1s0x0!8m2!3d39.916944!4d116.390833"
        val gp = resolver.extractLocal(googleUrl, rawUrl = googleUrl)
        assertNotNull(gp)
        assertEquals(39.916944, gp!!.point.latitude, 0.0001)
        assertEquals(116.390833, gp.point.longitude, 0.0001)

        val appleUrl = "https://maps.apple.com/?ll=39.90872,116.39748&q=Beijing"
        val ap = resolver.extractLocal(appleUrl, rawUrl = appleUrl)
        assertNotNull(ap)
        assertEquals("Beijing", ap!!.name)
        assertEquals(39.90872, ap.point.latitude, 0.0001)
    }

    @Test
    fun `returns null for unrelated URLs`() {
        assertNull(resolver.extractLocal("https://linux.do/t/topic/12345", rawUrl = "https://linux.do/t/topic/12345"))
    }

    @Test
    fun `compares semantic release versions accurately`() {
        assertTrue(ElevationAndUpdateClient.compareSemver("1.2.0", "1.1.0") > 0)
        assertTrue(ElevationAndUpdateClient.compareSemver("v1.1.1", "1.1.0") > 0)
        assertEquals(0, ElevationAndUpdateClient.compareSemver("v1.2.0", "1.2.0"))
        assertTrue(ElevationAndUpdateClient.compareSemver("1.0.1", "1.2.0") < 0)
    }
}
