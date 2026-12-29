package com.vanguard.launcher.domain.feed

import com.vanguard.launcher.data.model.FeedArticle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Secure, lightweight RSS 2.0 & Atom parser for the optional left-swipe News feed.
 * Security hardening:
 * - Strictly enforces HTTPS URLs (rejects HTTP/file/custom schemes and HTTPS->HTTP redirects)
 * - Caps response body at 1.5 MB and connect/read timeouts at 8s
 * - Hard-rejects XML DOCTYPE/ENTITY declarations and disables external entities (XXE mitigation)
 * - Strips HTML tags from summaries and only permits https:// article links
 */
object RssFeedRepository {

    private const val MAX_FEED_BYTES = 1_500_000
    private const val TIMEOUT_MS = 8_000
    private const val MAX_ITEMS_PER_FEED = 12

    suspend fun fetchFeeds(urls: List<String>): List<FeedArticle> = withContext(Dispatchers.IO) {
        val articles = mutableListOf<FeedArticle>()
        for (rawUrl in urls) {
            val cleanUrl = rawUrl.trim()
            if (!cleanUrl.startsWith("https://", ignoreCase = true)) continue
            runCatching {
                val xml = downloadHttpsText(cleanUrl)
                val host = runCatching { URL(cleanUrl).host.removePrefix("www.") }.getOrDefault("Feed")
                articles += parseXmlFeed(xml, defaultSource = host)
            }
        }
        articles.distinctBy { it.link.ifBlank { it.title } }.take(40)
    }

    private fun downloadHttpsText(urlStr: String): String {
        val url = URL(urlStr)
        require(url.protocol.equals("https", ignoreCase = true)) { "Only HTTPS feeds are permitted" }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "VanguardLauncher/1.0")
            setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            if (!conn.url.protocol.equals("https", ignoreCase = true)) {
                error("Blocked non-HTTPS redirect")
            }
            conn.inputStream.use { stream ->
                val bytes = stream.readNBytes(MAX_FEED_BYTES)
                String(bytes, Charsets.UTF_8)
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Pure DOM XML parser (works identically on Android runtime and JVM unit tests).
     */
    fun parseXmlFeed(xml: String, defaultSource: String = "News"): List<FeedArticle> {
        if (xml.contains("<!DOCTYPE", ignoreCase = true) || xml.contains("<!ENTITY", ignoreCase = true)) {
            throw SecurityException("Rejected XML feed containing DOCTYPE or ENTITY declarations.")
        }

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val root = doc.documentElement ?: return emptyList()

        val feedTitle = findDirectChildText(root, "title")
            ?: findNestedTitle(root)
            ?: defaultSource

        val items = mutableListOf<FeedArticle>()
        val rssNodes = doc.getElementsByTagName("item")
        val atomNodes = doc.getElementsByTagName("entry")
        val nodeList = if (rssNodes.length > 0) rssNodes else atomNodes

        for (i in 0 until nodeList.length) {
            if (items.size >= MAX_ITEMS_PER_FEED) break
            val element = nodeList.item(i) as? Element ?: continue
            val title = cleanText(findDirectChildText(element, "title").orEmpty())
            val rawSummary = findDirectChildText(element, "description")
                ?: findDirectChildText(element, "summary")
                ?: findDirectChildText(element, "content")
                ?: ""
            val rawLink = extractLink(element).trim()
            val pubDate = findDirectChildText(element, "pubDate")
                ?: findDirectChildText(element, "published")
                ?: findDirectChildText(element, "updated")
                ?: ""

            if (title.isNotBlank() && rawLink.startsWith("https://", ignoreCase = true)) {
                items += FeedArticle(
                    id = "${rawLink.hashCode()}_${items.size}",
                    title = title.take(180),
                    summary = cleanText(rawSummary).take(220),
                    link = rawLink,
                    source = cleanText(feedTitle).take(48).ifBlank { defaultSource },
                    publishedAt = pubDate.trim().take(32)
                )
            }
        }
        return items
    }

    private fun findNestedTitle(root: Element): String? {
        val channels = root.getElementsByTagName("channel")
        if (channels.length > 0) {
            val ch = channels.item(0) as? Element ?: return null
            return findDirectChildText(ch, "title")
        }
        return null
    }

    private fun findDirectChildText(parent: Element, tagName: String): String? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE && node.nodeName.equals(tagName, ignoreCase = true)) {
                val text = node.textContent
                if (!text.isNullOrBlank()) return text
            }
        }
        return null
    }

    private fun extractLink(entry: Element): String {
        val children = entry.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE && node.nodeName.equals("link", ignoreCase = true)) {
                val el = node as Element
                val href = el.getAttribute("href")
                if (!href.isNullOrBlank()) return href
                val text = el.textContent
                if (!text.isNullOrBlank()) return text
            }
        }
        return ""
    }

    private fun cleanText(raw: String): String {
        return raw
            .replace(Regex("<[^>]*>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
