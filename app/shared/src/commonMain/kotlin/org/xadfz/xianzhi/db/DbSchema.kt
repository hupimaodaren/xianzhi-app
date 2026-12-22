package org.xadfz.xianzhi.db

/** 表名、字段与栏目顺序常量，与数据构建期生成的库一致。 */
object DbSchema {
    const val TABLE_BOOKS = "books"
    const val TABLE_ARTS = "arts"

    // 一、西安市
    const val CAT_XIAN = "西安市 · 市志"
    const val CAT_DISTRICT = "西安市 · 区县志"
    const val CAT_XIAN_YEARBOOK = "西安市 · 年鉴"
    const val CAT_PROFESSIONAL = "西安市 · 专业志·部门志"
    const val CAT_LOCAL = "西安市 · 地情丛书"
    const val CAT_OLD = "西安市 · 旧志整理"

    // 二、陕西省
    const val CAT_SX_NATURE = "陕西省 · 自然"
    const val CAT_SX_AGRI_IND = "陕西省 · 农业与工业"
    const val CAT_SX_ECONOMY = "陕西省 · 经济"
    const val CAT_SX_POLITICS = "陕西省 · 政治"
    const val CAT_SX_CULTURE = "陕西省 · 文化"
    const val CAT_SX_SOCIETY = "陕西省 · 社会与人物"
    const val CAT_SX_YEARBOOK = "陕西省 · 年鉴"
    const val CAT_SX_LOCAL = "陕西省 · 地情丛书"

    // 三、其他市县
    const val CAT_CITY_XIANYANG = "其他市县 · 咸阳市"
    const val CAT_CITY_HANZHONG = "其他市县 · 汉中市"
    const val CAT_CITY_YANAN = "其他市县 · 延安市"
    const val CAT_CITY_BAOJI = "其他市县 · 宝鸡市"
    const val CAT_CITY_WEINAN = "其他市县 · 渭南市"
    const val CAT_CITY_ANKANG = "其他市县 · 安康市"
    const val CAT_CITY_YULIN = "其他市县 · 榆林市"
    const val CAT_CITY_SHANGLUO = "其他市县 · 商洛市"
    const val CAT_CITY_TONGCHUAN = "其他市县 · 铜川市"
    const val CAT_CITY_YANGLING = "其他市县 · 杨凌示范区"

    // 兼容旧引用别名
    const val CAT_YEARBOOK = CAT_XIAN_YEARBOOK

    /** 三大板块分组（用于首页两级分区展示） */
    val CATEGORY_GROUPS: List<Pair<String, List<String>>> = listOf(
        "西安市" to listOf(
            CAT_XIAN, CAT_DISTRICT, CAT_XIAN_YEARBOOK,
            CAT_PROFESSIONAL, CAT_LOCAL, CAT_OLD,
        ),
        "陕西省" to listOf(
            CAT_SX_NATURE, CAT_SX_AGRI_IND, CAT_SX_ECONOMY,
            CAT_SX_POLITICS, CAT_SX_CULTURE, CAT_SX_SOCIETY,
            CAT_SX_YEARBOOK, CAT_SX_LOCAL,
        ),
        "其他市县" to listOf(
            CAT_CITY_XIANYANG, CAT_CITY_HANZHONG, CAT_CITY_YANAN,
            CAT_CITY_BAOJI, CAT_CITY_WEINAN, CAT_CITY_ANKANG,
            CAT_CITY_YULIN, CAT_CITY_SHANGLUO, CAT_CITY_TONGCHUAN,
            CAT_CITY_YANGLING,
        ),
    )

    /** 首页栏目排列顺序（按三大板块展开） */
    val CATEGORY_ORDER: List<String> = CATEGORY_GROUPS.flatMap { it.second }
}
