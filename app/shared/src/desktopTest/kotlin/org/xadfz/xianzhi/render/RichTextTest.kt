package org.xadfz.xianzhi.render

import kotlin.test.Test
import kotlin.test.assertEquals

class RichTextTest {

    @Test
    fun parsesStandardImageMarkersAndBrokenHtmlTags() {
        val raw = """【<IMG src="t00298_00AA.jpg" OLDSRC=t00298_00AA.jpg>河】源于⟦img:W02012.jpg⟧"""
        val segs = parseSegments(raw)
        assertEquals(
            listOf(
                RichSegment.Text("【"),
                RichSegment.MissingGlyphPlaceholder("""<IMG src="t00298_00AA.jpg" OLDSRC=t00298_00AA.jpg>"""),
                RichSegment.Text("河】源于"),
                RichSegment.Image("W02012.jpg"),
            ),
            segs,
        )
    }

    @Test
    fun parsesAllObservedBrokenTagVariants() {
        val variants = listOf(
            """<img=10sx048_t00535_00_00112AA.jpg>""",
            """.JPG> src="T00755AA.JPG" OLDSRC=T00755AA.JPG>""",
            """IMG src="13_1.JPG" OLDSRC=13_1.JPG""",
            """IMGsrc="61_1.JPG"OLDSRC=61_1.JPG""",
            """OLDSRC=T00680_00CB.JPG>""",
        )
        for (v in variants) {
            val segs = parseSegments("前${v}后")
            assertEquals(
                listOf(
                    RichSegment.Text("前"),
                    RichSegment.MissingGlyphPlaceholder(v),
                    RichSegment.Text("后"),
                ),
                segs,
                "Failed to parse variant: $v",
            )
            assertEquals("前后", plainText("前${v}后"))
        }
    }

    @Test
    fun splitsCaptionAndBlockImageInSameParagraph() {
        val para = "表1—23　西安市各地逐月降水量状况\n⟦img:W020120312577468769432.gif⟧"
        val parts = splitParagraphParts(parseSegments(para)) { it.startsWith("W020") }
        assertEquals(
            listOf(
                ParagraphPart.Inline(listOf(RichSegment.Text("表1—23　西安市各地逐月降水量状况"))),
                ParagraphPart.BlockImage("W020120312577468769432.gif"),
            ),
            parts,
        )
    }

    @Test
    fun splitsMultipleConsecutiveBlockImages() {
        val para = "⟦img:a.jpg⟧\n⟦img:b.jpg⟧"
        val parts = splitParagraphParts(parseSegments(para)) { true }
        assertEquals(
            listOf(
                ParagraphPart.BlockImage("a.jpg"),
                ParagraphPart.BlockImage("b.jpg"),
            ),
            parts,
        )
    }

    @Test
    fun keepsMidSentenceImageInlineInsteadOfBlock() {
        val para = "土驭⟦img:W020100223138496879514.JPG⟧人伐东国"
        val parts = splitParagraphParts(parseSegments(para)) { true }
        assertEquals(
            listOf(
                ParagraphPart.Inline(
                    listOf(
                        RichSegment.Text("土驭"),
                        RichSegment.Image("W020100223138496879514.JPG"),
                        RichSegment.Text("人伐东国"),
                    ),
                ),
            ),
            parts,
        )
    }

    @Test
    fun splitsTrailingContentImageAfterPeriod() {
        val para = "相当于7月份一个月积温值。⟦img:W020120301600393446097.jpg⟧"
        val parts = splitParagraphParts(parseSegments(para)) { true }
        assertEquals(
            listOf(
                ParagraphPart.Inline(listOf(RichSegment.Text("相当于7月份一个月积温值。"))),
                ParagraphPart.BlockImage("W020120301600393446097.jpg"),
            ),
            parts,
        )
    }

    @Test
    fun plainTextStripsMarkersAndBrokenTags() {
        val raw = """【<IMG src="t00298_00AA.jpg" OLDSRC=t00298_00AA.jpg>河】⟦img:foo.jpg⟧水"""
        assertEquals("【河】水", plainText(raw))
    }

    @Test
    fun parsesAndExpandsBoxedMourningName() {
        val raw = "方品贤 ⟦box:王尧坤⟧ 王新荣"
        assertEquals(
            listOf(
                RichSegment.Text("方品贤 "),
                RichSegment.BoxedName("王尧坤"),
                RichSegment.Text(" 王新荣"),
            ),
            parseSegments(raw),
        )
        assertEquals("方品贤 王尧坤 王新荣", plainText(raw))
    }

    @Test
    fun parsesHeavyBoxDrawingTableWithMultiLineCellsAndCaption() {
        val para = """
            表1-1　轻纺工业概况
            ┏━━━━━━┳━━━━━━━━━┳━━━━━━━━━┓
            ┃    年  度  ┃  企业个数（个）  ┃  总产值  ┃
            ┃            ┃                  ┃ （万元） ┃
            ┣━━━━━━╋━━━━━━━━━╋━━━━━━━━━┫
            ┃    1979年  ┃    40            ┃    357   ┃
            ┣━━━━━━╋━━━━━━━━━╋━━━━━━━━━┫
            ┃    1985年  ┃    187           ┃    1963  ┃
            ┗━━━━━━┻━━━━━━━━━┻━━━━━━━━━┛
            注：统计口径含县以上企业。
        """.trimIndent()
        val t = parseTableParagraph(para)!!
        assertEquals("表1-1　轻纺工业概况", t.leadingText)
        assertEquals("注：统计口径含县以上企业。", t.trailingText)
        assertEquals(3, t.colCount)
        assertEquals(3, t.rows.size)
        assertEquals(true, t.rows[0].isHeader)
        assertEquals(listOf("年 度", "企业个数（个）", "总产值\n（万元）"), t.rows[0].cells.map { it.text })
        assertEquals(listOf("1979年", "40", "357"), t.rows[1].cells.map { it.text })
        assertEquals(listOf("1985年", "187", "1963"), t.rows[2].cells.map { it.text })
    }

    @Test
    fun parsesMultiLevelHeaderBoxTableWithColSpan() {
        val para = """
            ┏━━━━━━┳━━━━━━━━━━━━━━━┳━━━━━━━━━━━━━━━━━┓
            ┃            ┃    “三资”企业              ┃         合同利用外资额           ┃
            ┃            ┣━━━━━━┳━━━━━━━━╋━━━━━━━━┳━━━━━━━━┫
            ┃    行业    ┃    个数    ┃    占全省比重  ┃    金额        ┃    占全省比重  ┃
            ┣━━━━━━╋━━━━━━╋━━━━━━━━╋━━━━━━━━╋━━━━━━━━┫
            ┃   总计     ┃    100     ┃    100.0       ┃    15000       ┃    100.0       ┃
            ┗━━━━━━┻━━━━━━┻━━━━━━━━┻━━━━━━━━┻━━━━━━━━┛
        """.trimIndent()
        val t = parseTableParagraph(para)!!
        assertEquals(5, t.colCount)
        assertEquals(3, t.rows.size)
        assertEquals(true, t.rows[0].isHeader)
        assertEquals(true, t.rows[1].isHeader)
        assertEquals(false, t.rows[2].isHeader)
        assertEquals(listOf(1, 2, 2), t.rows[0].cells.map { it.colSpan })
        assertEquals(listOf("", "“三资”企业", "合同利用外资额"), t.rows[0].cells.map { it.text })
        assertEquals(listOf("行业", "个数", "占全省比重", "金额", "占全省比重"), t.rows[1].cells.map { it.text })
    }

    @Test
    fun parsesMarkdownPipeTable() {
        val para = """
            | 月份 | 1 | 2 | 合计 |
            | --- | --- | --- | --- |
            | 时数 | 141.1 | 126.1 | 267.2 |
        """.trimIndent()
        val t = parseTableParagraph(para)!!
        assertEquals(4, t.colCount)
        assertEquals(2, t.rows.size)
        assertEquals(true, t.rows[0].isHeader)
        assertEquals(listOf("月份", "1", "2", "合计"), t.rows[0].cells.map { it.text })
        assertEquals(listOf("时数", "141.1", "126.1", "267.2"), t.rows[1].cells.map { it.text })
    }

    @Test
    fun ignoresRegularProseParagraphs() {
        assertEquals(null, parseTableParagraph("普通志书正文段落，包含竖线 | 但并非表格。\n第二行也不是表格。"))
        assertEquals(null, parseTableParagraph("单行文字"))
    }

    @Test
    fun mergesBoxTableRowsSplitByBlankLines() {
        val body = "┃次别┃时间┃名称┃\n\n┃1┃1949年┃西北行政委员会┃\n\n┃2┃1950年┃工业厅┃"
        val paras = splitParagraphs(body)
        assertEquals(1, paras.size)
        val t = parseTableParagraph(paras[0])!!
        assertEquals(3, t.colCount)
        assertEquals(3, t.rows.size)
        assertEquals(listOf("1", "1949年", "西北行政委员会"), t.rows[1].cells.map { it.text })
    }

    @Test
    fun parsesOpenSidedBoxTableWithoutOuterBorders() {
        val para = """
            ━━━━━━━┳━━━━━━━━┳━━━━━━━
                县    名  ┃    产量(斤)    ┃    备    注  
            ━━━━━━━╋━━━━━━━━╋━━━━━━━
                留    坝  ┃  630000        ┃    铁矿三家  
            ━━━━━━━┻━━━━━━━━┻━━━━━━━
        """.trimIndent()
        val t = parseTableParagraph(para)!!
        assertEquals(3, t.colCount)
        assertEquals(2, t.rows.size)
        assertEquals(listOf("县 名", "产量(斤)", "备 注"), t.rows[0].cells.map { it.text })
        assertEquals(listOf("留 坝", "630000", "铁矿三家"), t.rows[1].cells.map { it.text })
    }

    @Test
    fun parsesBorderlessWhitespaceStatisticalTable() {
        val para = """
            　  表1.1　　  历年人口增长速度
            　  年  份　　  总人口(万人)　　 年均递增速度
            　  1949　　　　 249.19
            　  1952　　　　 273.50　　　　　  3.51％
            　  1957　　　　 325.62　　　　　  3.54％
            　  1965　　　　 412.33　　　　　  3.00％
        """.trimIndent()
        val t = parseTableParagraph(para)!!
        assertEquals(3, t.colCount)
        assertEquals(5, t.rows.size)
        assertEquals(true, t.rows[0].isHeader)
        assertEquals(false, t.rows[1].isHeader)
        assertEquals("表1.1　　  历年人口增长速度", t.leadingText)
        assertEquals(listOf("1952", "273.50", "3.51％"), t.rows[2].cells.map { it.text })
    }

    @Test
    fun parsesBorderlessRosterWithContinuationFolding() {
        val para = """
            序号　　 线别　  站  名  站中心里程　 等级  股道数  建站时间　　　 备注
            　　　　　　　　　　　　  (公里+米)
              1　　  陇海　  太  要  931+360　　　 4　　  5　　　  1960
              2　　  陇海　  潼  关  944+980　　　 3　　  5　  老站1931
            　　　　　　　　　　　　　　　　　　　　　　　　　 新站1960
              3　　  陇海　  孟  塬  956+593　　　 2　　  26　　　 1960
        """.trimIndent()
        val t = parseTableParagraph(para)!!
        assertEquals(true, t.rows[0].isHeader)
        assertEquals(true, t.rows[1].isHeader)
        val tongguan = t.rows.first { row -> row.cells.any { "潼" in it.text } }
        assertEquals(true, tongguan.cells.any { "老站1931\n新站1960" in it.text })
    }

    @Test
    fun doesNotMarkDataOnlyBorderlessChunkAsHeader() {
        val para = """
            上　　海　　  2499.1　　  3050.2　　  2245.5
            江　　苏　　  5233.0　　  6496.0　　  4011.6
            浙　　江　　  4740.3　　  5756.2　　  3198.5
            安　　徽　　  1418.7　　  1919.4　　  1184.5
        """.trimIndent()
        val t = parseTableParagraph(para)!!
        assertEquals(4, t.colCount)
        assertEquals(false, t.rows[0].isHeader)
    }

    @Test
    fun rejectsEditorialCommitteeNameGrids() {
        val para = """
            (以姓氏笔画为序)
                习  琳    王  新    王小彦    王少民    王作权
                王彦平    韦林珍    牛玉民    毛西康    田  桦
                付小青    刘玉平    孙亚政    杨文礼    杨发民
                李承宗    李鸿义    李润乾    李瑞林    辛建民
        """.trimIndent()
        assertEquals(null, parseTableParagraph(para))
    }

    @Test
    fun stripsTrailingMarkdownHorizontalRuleInSplitParagraphs() {
        val body = "第一段正文。\n\n第二段正文。\n\n---"
        assertEquals(listOf("第一段正文。", "第二段正文。"), splitParagraphs(body))
    }

    @Test
    fun collapsesAsciiMourningBoxesToInlineBoxMarker() {
        val body = """
            　　　　　　　　　　　  ┌───┐┌───┐
            名誉副主任委员  张剑霄  │高元白││蔡颐年│  杨春霖  陈怀孝
            　　　　　　　　　　　  └───┘└───┘
        """.trimIndent()
        val paras = splitParagraphs(body)
        assertEquals(1, paras.size)
        assertEquals("名誉副主任委员  张剑霄  ⟦box:高元白⟧ ⟦box:蔡颐年⟧  杨春霖  陈怀孝", paras[0])
        val segs = parseSegments(paras[0])
        assertEquals(
            listOf("高元白", "蔡颐年"),
            segs.filterIsInstance<RichSegment.BoxedName>().map { it.name },
        )
    }

    @Test
    fun collapsesAsciiMourningBoxWithCaptionTailAndSpacedName() {
        val body = """
            《陕西省志·邮电志》合影  ┌───┐
            编辑人员：刘德明│赵 青年│张仲考
            　　　　　　　　  └───┘
        """.trimIndent()
        val paras = splitParagraphs(body)
        assertEquals(1, paras.size)
        assertEquals("《陕西省志·邮电志》合影\n编辑人员：刘德明⟦box:赵青年⟧张仲考", paras[0])
    }

    @Test
    fun normalizesZhushiTagsAndNbsp() {
        val paras = splitParagraphs("农业劳模名录<注释①>&nbsp;正文")
        assertEquals(listOf("农业劳模名录[①] 正文"), paras)
        assertEquals("农业劳模名录[①] 正文", plainText("农业劳模名录<注释①>&nbsp;正文"))
    }

    @Test
    fun parsesEnclosedSingleColumnBoxCardAndRejectsFlattenedMonsterRow() {
        val card = """
            ┏━━━━━━┓
            ┃    耕层    ┃
            ┣━━━━━━┫
            ┃    心土层  ┃
            ┣━━━━━━┫
            ┃    底土层  ┃
            ┗━━━━━━┛
        """.trimIndent()
        val t = parseTableParagraph(card)!!
        assertEquals(1, t.colCount)
        assertEquals(3, t.rows.size)
        assertEquals(listOf("耕层", "心土层", "底土层"), t.rows.map { it.cells[0].text })

        // 压扁到单行的畸形超宽表（>40 列或单行 >8 列）应返回 null
        val flattened = (1..45).joinToString("┃") { "项$it" }
        assertEquals(null, parseTableParagraph("━━┳━━\n$flattened"))
    }

    @Test
    fun parsesInlineFormulasFractionSuperSubAndSummation() {
        val para = "评价公式 Pm=⟦sum:n;;i=1⟧⟦frac:B+C+D;;6⟧，水化学型为⟦ss:C;;Na;;Ⅰ⟧+⟦ss:C;;Na;;Ⅱ⟧。"
        val segs = parseSegments(para)
        assertEquals(
            RichSegment.Summation("n", "i=1"),
            segs.filterIsInstance<RichSegment.Summation>().single(),
        )
        assertEquals(
            RichSegment.Fraction("B+C+D", "6"),
            segs.filterIsInstance<RichSegment.Fraction>().single(),
        )
        assertEquals(
            listOf(
                RichSegment.SuperSub("C", "Na", "Ⅰ"),
                RichSegment.SuperSub("C", "Na", "Ⅱ"),
            ),
            segs.filterIsInstance<RichSegment.SuperSub>(),
        )
        assertEquals("评价公式 Pm=∑B+C+D/6，水化学型为CNaⅠ+CNaⅡ。", plainText(para))
    }
}
