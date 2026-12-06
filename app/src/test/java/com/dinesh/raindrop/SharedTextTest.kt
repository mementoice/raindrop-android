package com.dinesh.raindrop

import com.dinesh.raindrop.ui.common.isWebLink
import com.dinesh.raindrop.ui.common.parseSharedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedTextTest {
    @Test fun `bare link`() {
        assertEquals("https://example.com/a" to "", parseSharedText("https://example.com/a"))
    }

    @Test fun `title before link, as Chrome and many apps share`() {
        assertEquals(
            "https://example.com/post?id=1" to "A great post",
            parseSharedText("A great post https://example.com/post?id=1"),
        )
    }

    @Test fun `subject wins as title and trailing punctuation is dropped`() {
        assertEquals(
            "https://example.com/x" to "Subject line",
            parseSharedText("Look at this (https://example.com/x).", subject = "Subject line"),
        )
    }

    @Test fun `no link`() {
        val (link, title) = parseSharedText("just some words")
        assertNull(link)
        assertEquals("just some words", title)
    }

    @Test fun `web link check`() {
        assertTrue(isWebLink("https://example.com"))
        assertTrue(isWebLink(" http://example.com/path "))
        assertFalse(isWebLink("example.com"))
        assertFalse(isWebLink("ftp://example.com"))
    }
}
