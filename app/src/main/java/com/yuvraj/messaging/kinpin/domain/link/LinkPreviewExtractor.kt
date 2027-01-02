package com.yuvraj.messaging.kinpin.domain.link

import com.yuvraj.messaging.kinpin.domain.model.LinkPreview
import java.net.URI

object LinkPreviewExtractor {
    private val URL_REGEX = Regex("(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)")

    fun extractFirst(text: String): LinkPreview? {
        val match = URL_REGEX.find(text)?.value ?: return null
        return runCatching {
            val uri = URI(match)
            val host = uri.host?.removePrefix("www.") ?: return null
            val pathPart = uri.path?.trim('/')?.takeIf { it.isNotBlank() }
                ?.replace('-', ' ')
                ?.replace('_', ' ')
                ?.replace("/", " · ")
            val title = when {
                host.contains("github.com") -> "GitHub Repository"
                host.contains("youtube.com") || host.contains("youtu.be") -> "YouTube Video"
                host.contains("spotify.com") -> "Spotify Track"
                host.contains("maps.google") || host.contains("goo.gl") -> "Location Pin"
                host.contains("figma.com") -> "Figma Design"
                pathPart != null -> pathPart.replaceFirstChar { it.uppercase() }.take(64)
                else -> host.replaceFirstChar { it.uppercase() }
            }
            val subtitle = pathPart?.take(80) ?: match.take(80)
            LinkPreview(
                url = match,
                domain = host,
                title = title,
                subtitle = subtitle
            )
        }.getOrNull()
    }
}
