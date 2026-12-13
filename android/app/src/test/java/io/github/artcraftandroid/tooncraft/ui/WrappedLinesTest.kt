package io.github.artcraftandroid.tooncraft.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The alert's lines: cut within the text, whatever offsets the layout gave (the crash in 1.0.0-beta 19052). */
class WrappedLinesTest {
    @Test fun offsets_past_the_end_give_what_is_there() {
        // the crash: a translation 20 long measured, the 18-long original cut at 0..20
        val text = "Delete the project"
        assertEquals(listOf(text), wrappedLines(text, listOf(0 to 20)))
        assertEquals(listOf(""), wrappedLines("", listOf(0 to 5)))
        assertEquals(listOf("", ""), wrappedLines("ab", listOf(5 to 9, 2 to 1)))
    }

    @Test fun arabic_and_emoji_lines_are_cut_as_measured() {
        val text = "احذف المشروع 🎨 نهائياً؟"
        val cut = text.indexOf("🎨") + 2
        assertEquals(listOf("احذف المشروع 🎨", " نهائياً؟"), wrappedLines(text, listOf(0 to cut, cut to text.length)))
        assertEquals(text, wrappedLines(text, listOf(0 to cut, cut to text.length)).joinToString(""))
    }
}
