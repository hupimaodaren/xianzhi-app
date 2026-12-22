package org.xadfz.xianzhi.db

/** 表名、字段与栏目顺序常量，与数据构建期生成的库一致。 */
object DbSchema {
    const val TABLE_BOOKS = "books"
    const val TABLE_ARTS = "arts"

    const val CAT_SHAANXI_PROV = "陕西省志"
    const val CAT_SHAANXI_YEARBOOK = "陕西年鉴"
    const val CAT_CITY_COUNTY = "省内各市县志"
    const val CAT_CITY_COUNTY_YEARBOOK = "市县年鉴"
    const val CAT_XIAN = "西安市志"
    const val CAT_PROFESSIONAL = "专业志·部门志"
    const val CAT_YEARBOOK = "西安年鉴"
    const val CAT_LOCAL = "地情丛书"
    const val CAT_OLD = "旧志整理"

    // 兼容旧引用别名
    const val CAT_DISTRICT = CAT_CITY_COUNTY

    /** 首页栏目排列顺序 */
    val CATEGORY_ORDER = listOf(
        CAT_SHAANXI_PROV,
        CAT_SHAANXI_YEARBOOK,
        CAT_CITY_COUNTY,
        CAT_CITY_COUNTY_YEARBOOK,
        CAT_XIAN,
        CAT_PROFESSIONAL,
        CAT_YEARBOOK,
        CAT_LOCAL,
        CAT_OLD,
    )
}
