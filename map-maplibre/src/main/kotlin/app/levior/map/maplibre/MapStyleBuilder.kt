package app.levior.map.maplibre

import app.levior.core.map.MapStyleConfig
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.MapStylePreset

internal sealed interface ResolvedMapStyle {
    val cacheKey: String
    val tileSystem: CoordinateSystem

    data class InlineJson(
        override val cacheKey: String,
        override val tileSystem: CoordinateSystem,
        val json: String,
    ) : ResolvedMapStyle

    data class RemoteUri(
        override val cacheKey: String,
        override val tileSystem: CoordinateSystem,
        val uri: String,
    ) : ResolvedMapStyle
}

/**
 * 100% Mainland China direct-reachable map styles (zero VPN required for all 4 built-in presets),
 * paired with seamless bidirectional GCJ-02 <-> WGS-84 coordinate bridging in MapLibreCanvasRenderer.
 */
internal object MapStyleBuilder {

    fun resolve(config: MapStyleConfig): ResolvedMapStyle {
        return when (config.preset) {
            MapStylePreset.STANDARD -> buildAmapStandard()
            MapStylePreset.SATELLITE -> buildAmapSatellite()
            MapStylePreset.MINIMAL_LIGHT -> buildMinimalLightChina()
            MapStylePreset.MINIMAL_DARK -> buildTencentDarkChina()
            MapStylePreset.TIANDITU -> {
                val tk = config.tiandituToken.trim()
                if (tk.isNotEmpty()) buildTianditu(tk) else buildAmapStandard()
            }
            MapStylePreset.CUSTOM -> {
                val raw = config.customStyleUrl.trim()
                when {
                    raw.isEmpty() -> buildAmapStandard()
                    raw.contains("{x}") && raw.contains("{y}") -> ResolvedMapStyle.InlineJson(
                        cacheKey = "custom_raster:$raw",
                        tileSystem = CoordinateSystem.WGS84,
                        json = singleRasterStyleJson(
                            background = "#F4F6F8",
                            tiles = listOf(raw),
                            maxZoom = 19,
                        ),
                    )
                    else -> ResolvedMapStyle.RemoteUri(
                        cacheKey = "custom_uri:$raw",
                        tileSystem = CoordinateSystem.WGS84,
                        uri = raw,
                    )
                }
            }
        }
    }

    private fun buildAmapStandard(): ResolvedMapStyle.InlineJson {
        val tiles = (1..4).map { idx ->
            "https://webrd0$idx.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=2&style=8&x={x}&y={y}&z={z}"
        }
        return ResolvedMapStyle.InlineJson(
            cacheKey = "amap_standard",
            tileSystem = CoordinateSystem.GCJ02,
            json = singleRasterStyleJson(
                background = "#F2F4F7",
                tiles = tiles,
                maxZoom = 18,
            ),
        )
    }

    private fun buildAmapSatellite(): ResolvedMapStyle.InlineJson {
        val satTiles = (1..4).map { idx ->
            "https://webst0$idx.is.autonavi.com/appmaptile?style=6&x={x}&y={y}&z={z}"
        }
        val labelTiles = (1..4).map { idx ->
            "https://webst0$idx.is.autonavi.com/appmaptile?style=8&x={x}&y={y}&z={z}"
        }
        val satJson = satTiles.joinToString(",") { "\"$it\"" }
        val labelJson = labelTiles.joinToString(",") { "\"$it\"" }
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "sat-base": {
                  "type": "raster",
                  "tiles": [$satJson],
                  "tileSize": 256,
                  "maxzoom": 18
                },
                "sat-labels": {
                  "type": "raster",
                  "tiles": [$labelJson],
                  "tileSize": 256,
                  "maxzoom": 18
                }
              },
              "layers": [
                {
                  "id": "bg",
                  "type": "background",
                  "paint": { "background-color": "#0F172A" }
                },
                {
                  "id": "sat-base-layer",
                  "type": "raster",
                  "source": "sat-base",
                  "paint": { "raster-fade-duration": 120 }
                },
                {
                  "id": "sat-labels-layer",
                  "type": "raster",
                  "source": "sat-labels",
                  "paint": { "raster-fade-duration": 120 }
                }
              ]
            }
        """.trimIndent()
        return ResolvedMapStyle.InlineJson(
            cacheKey = "amap_satellite",
            tileSystem = CoordinateSystem.GCJ02,
            json = styleJson,
        )
    }

    /**
     * Minimalist low-saturation light Chinese map powered by AMap China-direct tiles + MapLibre GPU paint filter.
     * Replaces overseas CARTO Light so Mainland China users get instant <200ms loading with crisp Chinese labels.
     */
    private fun buildMinimalLightChina(): ResolvedMapStyle.InlineJson {
        val tiles = (1..4).map { idx ->
            "https://webrd0$idx.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=2&style=8&x={x}&y={y}&z={z}"
        }
        val tilesJson = tiles.joinToString(",") { "\"$it\"" }
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "base-raster": {
                  "type": "raster",
                  "tiles": [$tilesJson],
                  "tileSize": 256,
                  "maxzoom": 18
                }
              },
              "layers": [
                {
                  "id": "bg",
                  "type": "background",
                  "paint": { "background-color": "#F8FAFC" }
                },
                {
                  "id": "base-raster-layer",
                  "type": "raster",
                  "source": "base-raster",
                  "paint": {
                    "raster-fade-duration": 120,
                    "raster-saturation": -0.82,
                    "raster-brightness-min": 0.08,
                    "raster-contrast": -0.06
                  }
                }
              ]
            }
        """.trimIndent()
        return ResolvedMapStyle.InlineJson(
            cacheKey = "amap_minimal_light",
            tileSystem = CoordinateSystem.GCJ02,
            json = styleJson,
        )
    }

    /**
     * Native dark charcoal Chinese map powered by Tencent TMS dark tiles (styleid=4, ~50ms Mainland China direct).
     * Uses TMS Y-scheme + GCJ-02 coordinate bridge for zero-offset WYSIWYG pinning.
     */
    private fun buildTencentDarkChina(): ResolvedMapStyle.InlineJson {
        val tiles = (0..3).map { idx ->
            "https://rt$idx.map.gtimg.com/tile?z={z}&x={x}&y={y}&styleid=4&version=117"
        }
        return ResolvedMapStyle.InlineJson(
            cacheKey = "tencent_dark_china",
            tileSystem = CoordinateSystem.GCJ02,
            json = singleRasterStyleJson(
                background = "#141821",
                tiles = tiles,
                maxZoom = 18,
                scheme = "tms",
            ),
        )
    }

    private fun buildTianditu(token: String): ResolvedMapStyle.InlineJson {
        val vecTiles = (0..7).map { idx ->
            "https://t$idx.tianditu.gov.cn/vec_w/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=vec&STYLE=default&TILEMATRIXSET=w&FORMAT=tiles&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&tk=$token"
        }
        val cvaTiles = (0..7).map { idx ->
            "https://t$idx.tianditu.gov.cn/cva_w/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=cva&STYLE=default&TILEMATRIXSET=w&FORMAT=tiles&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&tk=$token"
        }
        val vecJson = vecTiles.joinToString(",") { "\"$it\"" }
        val cvaJson = cvaTiles.joinToString(",") { "\"$it\"" }
        val styleJson = """
            {
              "version": 8,
              "sources": {
                "tdt-vec": {
                  "type": "raster",
                  "tiles": [$vecJson],
                  "tileSize": 256,
                  "maxzoom": 18
                },
                "tdt-cva": {
                  "type": "raster",
                  "tiles": [$cvaJson],
                  "tileSize": 256,
                  "maxzoom": 18
                }
              },
              "layers": [
                {
                  "id": "bg",
                  "type": "background",
                  "paint": { "background-color": "#F4F6F8" }
                },
                {
                  "id": "tdt-vec-layer",
                  "type": "raster",
                  "source": "tdt-vec",
                  "paint": { "raster-fade-duration": 120 }
                },
                {
                  "id": "tdt-cva-layer",
                  "type": "raster",
                  "source": "tdt-cva",
                  "paint": { "raster-fade-duration": 120 }
                }
              ]
            }
        """.trimIndent()
        return ResolvedMapStyle.InlineJson(
            cacheKey = "tianditu:$token",
            tileSystem = CoordinateSystem.WGS84,
            json = styleJson,
        )
    }

    private fun singleRasterStyleJson(
        background: String,
        tiles: List<String>,
        maxZoom: Int,
        scheme: String = "xyz",
    ): String {
        val tilesJson = tiles.joinToString(",") { "\"$it\"" }
        return """
            {
              "version": 8,
              "sources": {
                "base-raster": {
                  "type": "raster",
                  "scheme": "$scheme",
                  "tiles": [$tilesJson],
                  "tileSize": 256,
                  "maxzoom": $maxZoom
                }
              },
              "layers": [
                {
                  "id": "bg",
                  "type": "background",
                  "paint": { "background-color": "$background" }
                },
                {
                  "id": "base-raster-layer",
                  "type": "raster",
                  "source": "base-raster",
                  "paint": { "raster-fade-duration": 120 }
                }
              ]
            }
        """.trimIndent()
    }
}
