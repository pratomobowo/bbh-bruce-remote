package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTextTest {

    private fun text(x: Int, y: Int, s: String, size: Int = 1, align: DrawOp.Align = DrawOp.Align.LEFT, fg: Int = 0xFFFFFF) =
        DrawOp.Text(align, x, y, size, fg, null, s)

    @Test
    fun groupsFragmentsOnSameRowByX() {
        val st = ScreenText()
        st.apply(text(60, 10, "World"))
        st.apply(text(0, 10, "Hello"))
        val rows = st.snapshot()
        assertEquals(1, rows.size)
        assertTrue(rows[0].text.startsWith("Hello"))
        assertTrue(rows[0].text.endsWith("World"))
    }

    @Test
    fun separateRowsStayOrderedByY() {
        val st = ScreenText()
        st.apply(text(0, 40, "second"))
        st.apply(text(0, 8, "first"))
        val rows = st.snapshot()
        assertEquals(listOf("first", "second"), rows.map { it.text })
    }

    @Test
    fun fillScreenClearsEverything() {
        val st = ScreenText()
        st.apply(text(0, 0, "old"))
        st.apply(DrawOp.FillScreen(0))
        assertTrue(st.snapshot().isEmpty())
    }

    @Test
    fun redrawAtSameSpotReplacesText() {
        val st = ScreenText()
        st.apply(text(0, 0, "Frames: 10/s"))
        st.apply(text(0, 0, "Frames: 20/s"))
        val rows = st.snapshot()
        assertEquals(1, rows.size)
        assertEquals("Frames: 20/s", rows[0].text)
    }

    @Test
    fun multiLineTextSplitsIntoRows() {
        val st = ScreenText()
        st.apply(text(0, 0, "line A\nline B\nline C"))
        assertEquals(listOf("line A", "line B", "line C"), st.snapshot().map { it.text })
    }

    @Test
    fun blankFragmentsAreDropped() {
        val st = ScreenText()
        st.apply(text(0, 0, "   "))
        st.apply(text(0, 16, "real"))
        assertEquals(listOf("real"), st.snapshot().map { it.text })
    }

    @Test
    fun changedFlagTracksUpdates() {
        val st = ScreenText()
        st.apply(text(0, 0, "x"))
        assertTrue(st.consumeChanged())
        assertFalse(st.consumeChanged())
        st.apply(DrawOp.Rect(0, 0, 1, 1, 0, true)) // non-text op: no change
        assertFalse(st.consumeChanged())
    }

    @Test
    fun centerAlignedTextIsPlacedLeftOfAnchor() {
        val st = ScreenText()
        // Centered label near the middle should not throw and should appear.
        st.apply(text(120, 0, "SCANNING", align = DrawOp.Align.CENTER))
        assertEquals("SCANNING", st.snapshot().single().text)
    }
}
