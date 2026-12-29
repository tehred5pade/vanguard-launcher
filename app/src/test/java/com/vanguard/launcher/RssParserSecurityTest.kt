package com.vanguard.launcher

import com.vanguard.launcher.domain.feed.RssFeedRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RssParserSecurityTest {

    @Test
    fun parsesHttpsRssItemsAndDropsCleartextHttpLinks() {
        val xml = """
            <rss version="2.0">
              <channel>
                <title>Tech News</title>
                <item>
                  <title>Secure Article</title>
                  <description>&lt;p&gt;Hello &amp; welcome&lt;/p&gt;</description>
                  <link>https://example.com/article-1</link>
                </item>
                <item>
                  <title>Insecure Article</title>
                  <description>Should be dropped</description>
                  <link>http://example.com/insecure</link>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val articles = RssFeedRepository.parseXmlFeed(xml)
        assertEquals(1, articles.size)
        assertEquals("Secure Article", articles[0].title)
        assertEquals("Hello & welcome", articles[0].summary)
        assertEquals("https://example.com/article-1", articles[0].link)
    }

    @Test
    fun rejectsXxeDoctypePayloads() {
        val malicious = """
            <?xml version="1.0"?>
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <rss><channel><item><title>&xxe;</title><link>https://example.com</link></item></channel></rss>
        """.trimIndent()

        var thrown = false
        try {
            RssFeedRepository.parseXmlFeed(malicious)
        } catch (_: SecurityException) {
            thrown = true
        }
        assertTrue("Expected SecurityException on DOCTYPE/ENTITY payload", thrown)
    }
}
