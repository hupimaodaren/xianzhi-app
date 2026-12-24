package org.xadfz.xianzhi.render

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RareCharInspectorTest {

    @Test
    fun detectsExtensionBlocksAndSurrogatePairs() {
        assertEquals("CJK Ext-G", rareCjkBlockName(0x306F4)) // 𰛴
        assertEquals("CJK Ext-G", rareCjkBlockName(0x30EDE)) // 𰻞
        assertEquals("CJK Ext-A", rareCjkBlockName(0x3400))
        assertEquals("CJK Ext-B", rareCjkBlockName(0x20000))
        assertNull(rareCjkBlockName('西'.code))
        assertNull(rareCjkBlockName('河'.code))
        assertNull(rareCjkBlockName('A'.code))
    }

    @Test
    fun inspectsRareCharsCountsAndMissingImages() {
        val body = "红光路𰛴河畔，考证𰛴河旧道⟦img:a.png⟧，兼及㐀字⟦img:b.gif⟧与⟦img:a.png⟧。"
        val report = inspectArticleGlyphs(
            title = "𰛴河源流考",
            body = body,
            existingMissingFilter = { it != "b.gif" },
        )
        assertEquals(2, report.rareChars.size)
        val first = report.rareChars[0]
        assertEquals("𰛴", first.glyph)
        assertEquals("U+306F4", first.unicodeLabel)
        assertEquals("CJK Ext-G", first.blockName)
        assertEquals(3, first.count) // 标题 1 + 正文 2

        val second = report.rareChars[1]
        assertEquals("㐀", second.glyph)
        assertEquals("U+3400", second.unicodeLabel)
        assertEquals("CJK Ext-A", second.blockName)
        assertEquals(1, second.count)

        assertEquals(listOf("a.png"), report.missingImageFiles)
        assertTrue(report.plainCharCount > 10)
    }

    @Test
    fun plainArticleHasEmptyRareList() {
        val report = inspectArticleGlyphs("西安市志", "大雁塔位于城南。")
        assertTrue(report.rareChars.isEmpty())
        assertTrue(report.missingImageFiles.isEmpty())
        assertEquals(8, report.plainCharCount)
    }
}
