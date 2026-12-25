package org.schabi.newpipe.local.feed

import org.junit.Assert.assertEquals
import org.junit.Test
import org.schabi.newpipe.local.feed.KmsMenu.Entry

class KmsMenuTest {
    private val menu = listOf(Entry("all"), Entry("reels"), Entry("live", false), Entry("music"), Entry("q:Football"))

    private fun ids(entries: List<Entry>) = entries.joinToString(" ") { it.id + if (it.visible) "" else "-" }

    @Test
    fun `a dragged button moves among the shown ones, hidden ones keep their place`() {
        assertEquals("all music live- q:Football reels", ids(KmsMenu.move(menu, 1, 3)))
        assertEquals("q:Football all live- reels music", ids(KmsMenu.move(menu, 3, 0)))
        assertEquals(ids(menu), ids(KmsMenu.move(menu, 2, 2)))
        assertEquals(ids(menu), ids(KmsMenu.move(menu, 1, 9)))
    }

    @Test
    fun `an own button searches for its new name, an app button only changes its label`() {
        assertEquals("q:Basket", KmsMenu.rename(menu, "q:Football", "Basket").last().id)
        val renamed = KmsMenu.rename(menu, "music", "Mes chansons")[3]
        assertEquals("music", renamed.id)
        assertEquals("Mes chansons", renamed.name)
    }
}
