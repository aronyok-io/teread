package org.teread.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecognitionTest {
    private val bounds = Bounds(10, 20, 30, 40)
    private val words = listOf(
        Word("First", bounds, 1, 1, 99f),
        Word("line", bounds, 1, 1, 99f),
        Word("Next", bounds, 2, 1, 99f),
        Word("Finally", bounds, 3, 2, 99f),
    )

    @Test
    fun keepsReadingOrderAndSeparators() {
        assertEquals("First line\nNext\n\nFinally", words.transcribe(words.selection(0, Selection.All)))
        assertEquals("First line", words.transcribe(words.selection(1, Selection.Line)))
        assertEquals("First line\nNext", words.transcribe(words.selection(2, Selection.Paragraph)))
        assertEquals("Next", words.transcribe(words.selection(2, Selection.Word)))
        assertEquals("", words.transcribe(words.selection(-1, Selection.All)))
    }

    @Test
    fun fitsPortraitAndLandscape() {
        assertEquals(Fit(0.5f, 50f, 0f), Fit.inside(200, 400, 200f, 200f))
        assertEquals(Fit(0.5f, 0f, 50f), Fit.inside(400, 200, 200f, 200f))
        assertTrue(bounds.contains(10f, 20f))
        assertFalse(bounds.contains(30f, 20f))
    }
}
