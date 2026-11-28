package app.levior.map.maplibre

import app.levior.core.model.CoordinateConverter
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.GeocodedPlace

/**
 * Lightweight 0ms offline Chinese cities & major landmarks fallback index
 * so basic destination jumping works even with zero network or no user API key.
 */
internal object ChinaOfflineGazetteer {

    private data class Entry(
        val name: String,
        val aliases: String,
        val address: String,
        val category: String,
        val latWgs84: Double,
        val lonWgs84: Double,
    )

    private val entries = listOf(
        Entry("北京市中心 · 天安门", "北京 beijing 天安门广场 故宫", "北京市 · 东城区", "地标", 39.90872, 116.39748),
        Entry("北京国贸 CBD", "北京 beijing guomao 国贸 朝阳", "北京市 · 朝阳区", "商圈", 39.90919, 116.46184),
        Entry("北京中关村", "北京 beijing zhongguancun 中关村 海淀", "北京市 · 海淀区", "商圈", 39.98342, 116.31683),
        Entry("北京南站", "北京 beijing nan 火车站 高铁站", "北京市 · 丰台区", "火车站", 39.86504, 116.37896),
        Entry("北京首都国际机场", "北京 beijing airport 机场 首都机场", "北京市 · 顺义区", "机场", 40.07986, 116.60311),
        Entry("上海市中心 · 人民广场", "上海 shanghai 人民广场", "上海市 · 黄浦区", "地标", 31.23042, 121.47370),
        Entry("上海陆家嘴", "上海 陆家嘴 东方明珠 浦东", "上海市 · 浦东新区", "商圈", 31.23969, 121.49976),
        Entry("上海外滩", "上海 外滩 南京路", "上海市 · 黄浦区", "地标", 31.24022, 121.49050),
        Entry("上海虹桥火车站", "上海 虹桥 火车站 高铁站", "上海市 · 闵行区", "火车站", 31.19412, 121.32049),
        Entry("广州市中心 · 珠江新城", "广州 guangzhou 珠江新城 天河", "广东省 · 广州市 · 天河区", "商圈", 23.11926, 113.32121),
        Entry("广州塔", "广州 小蛮腰 海珠", "广东省 · 广州市 · 海珠区", "地标", 23.10641, 113.32446),
        Entry("广州南站", "广州 火车站 高铁站", "广东省 · 广州市 · 番禺区", "火车站", 22.98889, 113.26905),
        Entry("深圳市中心 · 福田 CBD", "深圳 shenzhen 福田 市民中心", "广东省 · 深圳市 · 福田区", "商圈", 22.54310, 114.05787),
        Entry("深圳南山科技园", "深圳 南山 科技园 腾讯", "广东省 · 深圳市 · 南山区", "商圈", 22.54050, 113.95290),
        Entry("深圳北站", "深圳 火车站 高铁站", "广东省 · 深圳市 · 龙华区", "火车站", 22.60972, 114.02911),
        Entry("杭州市中心 · 西湖", "杭州 hangzhou 西湖 湖滨", "浙江省 · 杭州市 · 西湖区", "地标", 30.25906, 120.14873),
        Entry("杭州东站", "杭州 火车站 高铁站", "浙江省 · 杭州市 · 上城区", "火车站", 30.29100, 120.21290),
        Entry("成都市中心 · 春熙路", "成都 chengdu 春熙路 太古里 天府广场", "四川省 · 成都市 · 锦江区", "商圈", 30.65735, 104.07938),
        Entry("成都东站", "成都 火车站 高铁站", "四川省 · 成都市 · 成华区", "火车站", 30.62957, 104.14155),
        Entry("重庆市中心 · 解放碑", "重庆 chongqing 解放碑 洪崖洞", "重庆市 · 渝中区", "地标", 29.55712, 106.57707),
        Entry("武汉市中心 · 江汉路", "武汉 wuhan 江汉路 光谷 黄鹤楼", "湖北省 · 武汉市 · 江汉区", "商圈", 30.58012, 114.28965),
        Entry("南京市中心 · 新街口", "南京 nanjing 新街口 夫子庙", "江苏省 · 南京市 · 秦淮区", "商圈", 32.04180, 118.78413),
        Entry("西安市中心 · 钟楼", "西安 xian 钟楼 大雁塔", "陕西省 · 西安市 · 碑林区", "地标", 34.25943, 108.94704),
        Entry("长沙市中心 · 五一广场", "长沙 changsha 五一广场 橘子洲 国金中心 IFS", "湖南省 · 长沙市 · 芙蓉区", "商圈", 28.19560, 112.97650),
        Entry("长沙南站", "长沙 火车站 高铁站", "湖南省 · 长沙市 · 雨花区", "火车站", 28.14697, 113.06535),
        Entry("天津市中心 · 滨江道", "天津 tianjin 滨江道 天津之眼", "天津市 · 和平区", "商圈", 39.12352, 117.19937),
        Entry("苏州市中心 · 观前街", "苏州 suzhou 观前街 金鸡湖", "江苏省 · 苏州市 · 姑苏区", "商圈", 31.31141, 120.62120),
        Entry("郑州市中心 · 二七广场", "郑州 zhengzhou 二七广场", "河南省 · 郑州市 · 二七区", "地标", 34.75246, 113.66541),
        Entry("青岛市中心 · 五四广场", "青岛 qingdao 五四广场 栈桥", "山东省 · 青岛市 · 市南区", "地标", 36.06378, 120.38068),
        Entry("厦门市中心 · 中山路", "厦门 xiamen 中山路 鼓浪屿", "福建省 · 厦门市 · 思明区", "地标", 24.45354, 118.08190),
        Entry("济南市中心 · 泉城广场", "济南 jinan 泉城广场 趵突泉", "山东省 · 济南市 · 历下区", "地标", 36.66123, 117.02116),
        Entry("合肥市中心 · 淮河路", "合肥 hefei 淮河路 天鹅湖", "安徽省 · 合肥市 · 庐阳区", "商圈", 31.86390, 117.28304),
        Entry("福州市中心 · 三坊七巷", "福州 fuzhou 三坊七巷", "福建省 · 福州市 · 鼓楼区", "地标", 26.08220, 119.29650),
        Entry("昆明市中心 · 南屏街", "昆明 kunming 南屏街 滇池", "云南省 · 昆明市 · 五华区", "商圈", 25.03772, 102.71225),
        Entry("大连市中心 · 星海广场", "大连 dalian 星海广场", "辽宁省 · 大连市 · 沙河口区", "地标", 38.88255, 121.58821),
        Entry("沈阳市中心 · 中街", "沈阳 shenyang 中街 故宫", "辽宁省 · 沈阳市 · 沈河区", "商圈", 41.80271, 123.46118),
        Entry("哈尔滨市中心 · 中央大街", "哈尔滨 haerbin 中央大街 冰雪大世界", "黑龙江省 · 哈尔滨市 · 道里区", "地标", 45.77322, 126.62039),
        Entry("南昌市中心 · 八一广场", "南昌 nanchang 八一广场 滕王阁", "江西省 · 南昌市 · 东湖区", "地标", 28.67410, 115.90440),
        Entry("南宁市中心 · 朝阳广场", "南宁 nanning 朝阳广场", "广西 · 南宁市 · 兴宁区", "商圈", 22.81700, 108.32000),
        Entry("贵阳市中心 · 喷水池", "贵阳 guiyang 喷水池 甲秀楼", "贵州省 · 贵阳市 · 云岩区", "商圈", 26.58671, 106.71348),
        Entry("海口市中心 · 骑楼老街", "海口 haikou 骑楼", "海南省 · 海口市 · 龙华区", "地标", 20.04422, 110.34222),
        Entry("三亚市中心 · 三亚湾", "三亚 sanya 亚龙湾 海棠湾", "海南省 · 三亚市 · 天涯区", "地标", 18.25285, 109.51191),
        Entry("香港中环", "香港 hongkong 中环 维多利亚港 尖沙咀", "香港特别行政区 · 中西区", "商圈", 22.28194, 114.15806),
        Entry("澳门大三巴", "澳门 macau 大三巴 氹仔", "澳门特别行政区", "地标", 22.19741, 113.54083),
        Entry("台北 101", "台北 taipei 101 西门町", "台湾省 · 台北市 · 信义区", "地标", 25.03396, 121.56447),
    )

    fun match(query: String, biasCenter: GeoPoint?): List<GeocodedPlace> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        return entries
            .filter { e ->
                e.name.lowercase().contains(q) ||
                    e.aliases.lowercase().contains(q) ||
                    e.address.lowercase().contains(q)
            }
            .map { e ->
                val pt = GeoPoint(e.latWgs84, e.lonWgs84, CoordinateSystem.WGS84)
                GeocodedPlace(
                    name = e.name,
                    address = e.address,
                    point = pt,
                    category = e.category,
                    district = e.address.substringBefore(" · "),
                    distanceMeters = biasCenter?.let { CoordinateConverter.distanceMeters(it, pt) },
                    source = "离线词典",
                )
            }
            .sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
            .take(6)
    }
}
