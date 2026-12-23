package com.ningyvu.mteam

import com.ningyvu.mteam.util.BbBlock
import com.ningyvu.mteam.util.BbCodeParser
import com.ningyvu.mteam.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class BbCodeAndFormattersTest {

    @Test
    fun bbCodeParser_extractsTextImagesLinksQuotesAndCode() {
        val raw = """
            [b]电影介绍[/b]
            [img]https://example.com/poster.jpg[/img]
            查看详情：[url=https://imdb.com/title/tt0816692]IMDb页面[/url]
            [quote]这是引用内容[/quote]
            [code]Video: HEVC 2160p[/code]
        """.trimIndent()

        val blocks = BbCodeParser.parse(raw)
        assertEquals(5, blocks.size)
        assertEquals("电影介绍", (blocks[0] as BbBlock.Text).text)
        assertEquals("https://example.com/poster.jpg", (blocks[1] as BbBlock.Image).url)

        val linkBlock = blocks[2] as BbBlock.Text
        assertTrue(linkBlock.text.contains("IMDb页面"))
        assertEquals(1, linkBlock.links.size)
        assertEquals("https://imdb.com/title/tt0816692", linkBlock.links[0].url)

        assertEquals("这是引用内容", (blocks[3] as BbBlock.Quote).text)
        assertEquals("Video: HEVC 2160p", (blocks[4] as BbBlock.Code).text)
    }

    @Test
    fun formatters_formatsSizesAndRemainingTimeCorrectly() {
        assertEquals("0 B", Formatters.formatBytes(0L))
        assertEquals("1.00 KB", Formatters.formatBytes(1024L))
        assertEquals("1.50 GB", Formatters.formatBytes(1610612736L))
        assertEquals("123.5K", Formatters.formatBonus(123456.0))
        assertEquals("∞", Formatters.formatShareRate(-1.0))

        val now = LocalDateTime.of(2026, 12, 23, 12, 0, 0)
        assertEquals("剩2时30分", Formatters.formatRemainingTime("2026-12-23 14:30:00", now))
        assertNull(Formatters.formatRemainingTime("2026-12-23 11:00:00", now))
        assertEquals("Movie_2026.torrent", Formatters.buildTorrentFileName("Movie/2026"))
    }
}
