package com.ningyvu.mteam.util

sealed interface BbBlock {
    data class Text(val text: String, val links: List<TextLink> = emptyList()) : BbBlock
    data class Image(val url: String) : BbBlock
    data class Quote(val text: String) : BbBlock
    data class Code(val text: String) : BbBlock
}

data class TextLink(
    val start: Int,
    val end: Int,
    val url: String,
)

/**
 * Unified description & comment parser supporting M-Team's mixed BBCode, Markdown, and HTML content.
 */
object BbCodeParser {
    // Matches block-level elements in a single pass:
    // 1. BBCode [img]...[/img]
    // 2. BBCode [quote]...[/quote]
    // 3. BBCode [code]...[/code]
    // 4. Markdown fenced code ```...```
    // 5. Markdown clickable image [![alt](imgUrl)](linkUrl) -> extracts imgUrl
    // 6. Markdown image ![alt](imgUrl "optional title")
    // 7. HTML <img ... src="url" ...>
    private val blockElementRegex = Regex(
        """\[img(?:=[^\]]*)?](.*?)\[/img]""" +
            """|\[quote(?:=[^\]]*)?](.*?)\[/quote]""" +
            """|\[code(?:=[^\]]*)?](.*?)\[/code]""" +
            """|```[^\n]*\n(.*?)```""" +
            """|\[!\[[^\]]*]\(\s*<?(https?://[^\s)>"]+)>?(?:\s+["'][^"']*["'])?\s*\)]\([^)]+\)""" +
            """|!\[[^\]]*]\(\s*<?(https?://[^\s)>"]+)>?(?:\s+["'][^"']*["'])?\s*\)""" +
            """|<img\b[^>]*?\bsrc\s*=\s*["']?(https?://[^"'\s>]+)["']?[^>]*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val bbUrlWithParamRegex = Regex(
        """\[url=([^\]]+)](.*?)\[/url]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val bbUrlSimpleRegex = Regex(
        """\[url](.*?)\[/url]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val htmlLinkRegex = Regex(
        """<a\b[^>]*?\bhref\s*=\s*["']?(https?://[^"'\s>]+)["']?[^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val combinedLinkRegex = Regex(
        """\[url=([^\]]+)](.*?)\[/url]""" +
            """|\[url](.*?)\[/url]""" +
            """|\[([^\]]+)]\(\s*<?(https?://[^\s)>"]+)>?\s*\)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val stripBbTagRegex = Regex(
        """\[/?(?:b|i|u|s|color|size|font|center|left|right|align|list|indent|spoiler|hide|mediainfo|table|tr|td|th|hr|\*)(?:=[^\]]*)?]""",
        RegexOption.IGNORE_CASE,
    )

    private val htmlTagRegex = Regex("""<[^>]+>""")

    private val markdownHeadingRegex = Regex("""(?m)^\s*#{1,6}\s+""")
    private val markdownBoldItalicRegex = Regex("""(\*\*|__)(.*?)\1""")
    private val markdownInlineCodeRegex = Regex("""`([^`\n]+)`""")
    private val markdownRuleRegex = Regex("""(?m)^\s*([-*_]){3,}\s*$""")

    fun parse(raw: String): List<BbBlock> {
        if (raw.isBlank()) return emptyList()
        val normalized = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p\s*>""", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("""<p\b[^>]*>""", RegexOption.IGNORE_CASE), "")

        val blocks = mutableListOf<BbBlock>()
        var lastIndex = 0

        for (match in blockElementRegex.findAll(normalized)) {
            if (match.range.first > lastIndex) {
                val segment = normalized.substring(lastIndex, match.range.first)
                parseTextAndQuotes(segment, blocks)
            }

            val bbImgUrl = match.groups[1]?.value?.trim()
            val bbQuote = match.groups[2]?.value?.trim()
            val bbCode = match.groups[3]?.value?.trim()
            val mdCode = match.groups[4]?.value?.trim()
            val mdLinkedImg = match.groups[5]?.value?.trim()
            val mdImg = match.groups[6]?.value?.trim()
            val htmlImg = match.groups[7]?.value?.trim()

            when {
                !bbImgUrl.isNullOrBlank() -> addImageIfValid(bbImgUrl, blocks)
                !mdLinkedImg.isNullOrBlank() -> addImageIfValid(mdLinkedImg, blocks)
                !mdImg.isNullOrBlank() -> addImageIfValid(mdImg, blocks)
                !htmlImg.isNullOrBlank() -> addImageIfValid(htmlImg, blocks)
                !bbQuote.isNullOrBlank() -> {
                    val cleaned = stripAllTags(bbQuote).trim()
                    if (cleaned.isNotEmpty()) blocks.add(BbBlock.Quote(cleaned))
                }
                !bbCode.isNullOrBlank() -> blocks.add(BbBlock.Code(bbCode))
                !mdCode.isNullOrBlank() -> blocks.add(BbBlock.Code(mdCode))
            }

            lastIndex = match.range.last + 1
        }

        if (lastIndex < normalized.length) {
            parseTextAndQuotes(normalized.substring(lastIndex), blocks)
        }

        return blocks
    }

    private fun addImageIfValid(rawUrl: String, out: MutableList<BbBlock>) {
        val cleanUrl = decodeHtmlEntities(rawUrl.trim().removeSurrounding("\"").removeSurrounding("'"))
        if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
            out.add(BbBlock.Image(cleanUrl))
        }
    }

    private fun parseTextAndQuotes(segment: String, out: MutableList<BbBlock>) {
        if (segment.isBlank()) return
        // Split consecutive markdown blockquote lines (`> ...`) from regular text
        val lines = segment.split("\n")
        val textBuffer = StringBuilder()
        val quoteBuffer = StringBuilder()

        fun flushText() {
            if (textBuffer.isNotEmpty()) {
                parseTextBlock(textBuffer.toString())?.let { out.add(it) }
                textBuffer.setLength(0)
            }
        }

        fun flushQuote() {
            if (quoteBuffer.isNotEmpty()) {
                val cleaned = stripAllTags(quoteBuffer.toString()).trim()
                if (cleaned.isNotEmpty()) out.add(BbBlock.Quote(cleaned))
                quoteBuffer.setLength(0)
            }
        }

        for (line in lines) {
            val trimmedStart = line.trimStart()
            if (trimmedStart.startsWith(">")) {
                flushText()
                if (quoteBuffer.isNotEmpty()) quoteBuffer.append('\n')
                quoteBuffer.append(trimmedStart.removePrefix(">").trimStart())
            } else {
                flushQuote()
                if (textBuffer.isNotEmpty()) textBuffer.append('\n')
                textBuffer.append(line)
            }
        }
        flushQuote()
        flushText()
    }

    private fun parseTextBlock(segment: String): BbBlock.Text? {
        val links = mutableListOf<TextLink>()
        val sb = StringBuilder()

        // Convert HTML <a href="...">label</a> into BBCode [url=...]label[/url] before stripping tags
        var working = htmlLinkRegex.replace(segment) { m ->
            val href = m.groupValues[1]
            val label = htmlTagRegex.replace(m.groupValues[2], "").ifBlank { href }
            "[url=$href]$label[/url]"
        }
        working = stripBbTagRegex.replace(working, "")
        working = htmlTagRegex.replace(working, "")
        working = markdownHeadingRegex.replace(working, "")
        working = markdownRuleRegex.replace(working, "")
        working = markdownBoldItalicRegex.replace(working) { it.groupValues[2] }
        working = markdownInlineCodeRegex.replace(working) { it.groupValues[1] }
        working = decodeHtmlEntities(working)

        var cursor = 0
        for (m in combinedLinkRegex.findAll(working)) {
            if (m.range.first > cursor) {
                sb.append(working.substring(cursor, m.range.first))
            }
            val bbParamUrl = m.groups[1]?.value?.trim()
            val bbParamLabel = m.groups[2]?.value?.trim()
            val bbSimpleUrl = m.groups[3]?.value?.trim()
            val mdLabel = m.groups[4]?.value?.trim()
            val mdUrl = m.groups[5]?.value?.trim()

            val targetUrl = (bbParamUrl ?: bbSimpleUrl ?: mdUrl).orEmpty().removeSurrounding("\"")
            val displayLabel = (bbParamLabel?.takeIf { it.isNotBlank() }
                ?: mdLabel?.takeIf { it.isNotBlank() }
                ?: targetUrl)

            if (displayLabel.isNotBlank()) {
                val start = sb.length
                sb.append(displayLabel)
                val end = sb.length
                if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
                    links.add(TextLink(start, end, targetUrl))
                }
            }
            cursor = m.range.last + 1
        }
        if (cursor < working.length) {
            sb.append(working.substring(cursor))
        }

        val rawCombined = sb.toString()
        val cleanedText = rawCombined
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()

        if (cleanedText.isEmpty()) return null

        val leadingTrim = rawCombined.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val adjustedLinks = links.mapNotNull { link ->
            val s = (link.start - leadingTrim).coerceAtLeast(0)
            val e = (link.end - leadingTrim).coerceAtMost(cleanedText.length)
            if (s < e) link.copy(start = s, end = e) else null
        }

        return BbBlock.Text(cleanedText, adjustedLinks)
    }

    fun stripAllTags(raw: String): String {
        var result = bbUrlWithParamRegex.replace(raw) { it.groups[2]?.value.orEmpty() }
        result = bbUrlSimpleRegex.replace(result) { it.groups[1]?.value.orEmpty() }
        result = htmlLinkRegex.replace(result) { it.groups[2]?.value.orEmpty() }
        result = stripBbTagRegex.replace(result, "")
        result = htmlTagRegex.replace(result, "")
        result = markdownBoldItalicRegex.replace(result) { it.groupValues[2] }
        result = decodeHtmlEntities(result)
        return result.replace(Regex("""\n{3,}"""), "\n\n")
    }

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
    }
}
