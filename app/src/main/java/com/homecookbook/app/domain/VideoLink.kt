package com.homecookbook.app.domain

import java.net.URI
import java.net.URISyntaxException

/** The video link a recipe can carry (usually YouTube), as typed or pasted into the editor. */
object VideoLink {
    private val WEB_LINK = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    /**
     * The web address to open for what was typed, or null if it isn't one.
     * Takes the first link out of shared text ("Watch this! https://youtu.be/…") and adds https:// when it was left off.
     */
    fun of(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val candidate = WEB_LINK.find(trimmed)?.value
            ?: trimmed.takeIf { it.none(Char::isWhitespace) }?.let { "https://$it" }
            ?: return null
        val host = hostOf(candidate) ?: return null
        return candidate.takeIf { '.' in host && !host.startsWith('.') && !host.endsWith('.') }
    }

    fun isYouTube(url: String): Boolean {
        val host = hostOf(url)?.lowercase() ?: return false
        return host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com")
    }

    private fun hostOf(url: String): String? = try {
        URI(url).host
    } catch (e: URISyntaxException) {
        null
    }
}
