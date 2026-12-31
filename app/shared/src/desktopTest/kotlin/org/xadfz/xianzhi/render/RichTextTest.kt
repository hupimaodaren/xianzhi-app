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
}
