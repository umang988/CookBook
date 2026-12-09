package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoLinkTest {
    @Test fun `a full link is kept as it is`() {
        assertEquals("https://www.youtube.com/watch?v=abc123", VideoLink.of("https://www.youtube.com/watch?v=abc123"))
    }

    @Test fun `spaces around the link are dropped`() {
        assertEquals("https://youtu.be/abc123", VideoLink.of("  https://youtu.be/abc123 \n"))
    }

    @Test fun `a link typed without https gets it`() {
        assertEquals("https://youtu.be/abc123", VideoLink.of("youtu.be/abc123"))
        assertEquals("https://www.youtube.com/watch?v=abc", VideoLink.of("www.youtube.com/watch?v=abc"))
    }

    @Test fun `the link is picked out of shared text`() {
        assertEquals("https://youtu.be/abc123?si=x", VideoLink.of("Watch this! https://youtu.be/abc123?si=x via YouTube"))
    }

    @Test fun `blank or wordy text is not a link`() {
        assertNull(VideoLink.of(""))
        assertNull(VideoLink.of("   "))
        assertNull(VideoLink.of("chole recipe"))
        assertNull(VideoLink.of("youtube"))
        assertNull(VideoLink.of("https://"))
    }

    @Test fun `YouTube links are told apart from other sites`() {
        assertTrue(VideoLink.isYouTube("https://www.youtube.com/watch?v=abc"))
        assertTrue(VideoLink.isYouTube("https://m.youtube.com/watch?v=abc"))
        assertTrue(VideoLink.isYouTube("https://youtu.be/abc"))
        assertTrue(VideoLink.isYouTube("https://youtube.com/shorts/abc"))
        assertFalse(VideoLink.isYouTube("https://www.instagram.com/reel/abc"))
        assertFalse(VideoLink.isYouTube("https://notyoutube.com/abc"))
    }
}
