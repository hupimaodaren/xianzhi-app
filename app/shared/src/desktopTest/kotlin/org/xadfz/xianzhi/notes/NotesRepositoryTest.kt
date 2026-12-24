package org.xadfz.xianzhi.notes

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesRepositoryTest {

    private val tmpFile = Files.createTempFile("xianzhi-notes-test-", ".db").toFile()
    private val repo = NotesRepository(tmpFile.absolutePath)

    @AfterTest
    fun tearDown() {
        repo.close()
        tmpFile.delete()
    }

    @Test
    fun addListAndRemoveNotes() {
        assertNull(repo.add(1L, "篇一", "b1", "西安市志", "   "))
        val id1 = repo.add(1L, "篇一", "b1", "西安市志", "第一条批注")
        val id2 = repo.add(1L, "篇一", "b1", "西安市志", "第二条批注")
        val id3 = repo.add(2L, "篇二", "b2", "长安县志", "跨书摘录")
        assertNotNull(id1)
        assertNotNull(id2)
        assertNotNull(id3)

        val art1 = repo.listForArticle(1L)
        assertEquals(2, art1.size)
        assertEquals("第二条批注", art1[0].content)
        assertEquals("第一条批注", art1[1].content)

        val all = repo.listAll()
        assertEquals(3, all.size)
        assertEquals("跨书摘录", all[0].content)

        repo.remove(id2)
        assertEquals(1, repo.listForArticle(1L).size)
        assertEquals(2, repo.listAll().size)
        assertTrue(repo.version >= 4)
    }
}
