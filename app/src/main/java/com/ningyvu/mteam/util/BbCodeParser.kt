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

object BbCodeParser {
    private val blockTagRegex = Regex(
        """\[img(?:=[^\]]*)?](.*?)\[/img]|\[quote(?:=[^\]]*)?](.*?)\[/quote]|\[code(?:=[^\]]*)?](.*?)\[/code]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val urlTagWithParamRegex = Regex(
        """\[url=([^\]]+)](.*?)\[/url]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val urlTagSimpleRegex = Regex(
        """\[url](.*?)\[/url]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val stripTagRegex = Regex(
        """\[/?(?:b|i|u|s|color|size|font|center|left|right|align|list|indent|spoiler|hide|mediainfo|\*)(?:=[^\]]*)?]""",
        RegexOption.IGNORE_CASE,
    )

    private val htmlTagRegex = Regex("""<[^>]+>""")

    fun parse(raw: String): List<BbBlock> {
        if (raw.isBlank()) return emptyList()
        val normalized = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")

        val blocks = mutableListOf<BbBlock>()
        var lastIndex = 0

        for (match in blockTagRegex.findAll(normalized)) {
            if (match.range.first > lastIndex) {
                val segment = normalized.substring(lastIndex, match.range.first)
                parseTextBlock(segment)?.let { blocks.add(it) }
            }

            val imgUrl = match.groups[1]?.value?.trim()
            val quoteBody = match.groups[2]?.value?.trim()
            val codeBody = match.groups[3]?.value?.trim()

            when {
                !imgUrl.isNullOrBlank() -> {
                    val cleanUrl = imgUrl.trim().removeSurrounding("\"").removeSurrounding("'")
                    if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                        blocks.add(BbBlock.Image(cleanUrl))
                    }
                }
                !quoteBody.isNullOrBlank() -> {
                    val cleaned = stripAllTags(quoteBody).trim()
                    if (cleaned.isNotEmpty()) {
                        blocks.add(BbBlock.Quote(cleaned))
                    }
                }
                !codeBody.isNullOrBlank() -> {
                    blocks.add(BbBlock.Code(codeBody))
                }
            }
            lastIndex = match.range.last + 1
        }

        if (lastIndex < normalized.length) {
            parseTextBlock(normalized.substring(lastIndex))?.let { blocks.add(it) }
        }

        return blocks
    }

    private fun parseTextBlock(segment: String): BbBlock.Text? {
        val links = mutableListOf<TextLink>()
        val sb = StringBuilder()

        // Replace [url=...]label[/url] and [url]...[/url] while tracking link spans
        var working = segment
        // Strip non-link formatting tags first so indices stay clean
        working = stripTagRegex.replace(working, "")
        working = htmlTagRegex.replace(working, "")

        val combinedUrlRegex = Regex(
            """\[url=([^\]]+)](.*?)\[/url]|\[url](.*?)\[/url]""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        var cursor = 0
        for (m in combinedUrlRegex.findAll(working)) {
            if (m.range.first > cursor) {
                sb.append(working.substring(cursor, m.range.first))
            }
            val paramUrl = m.groups[1]?.value?.trim()
            val paramLabel = m.groups[2]?.value?.trim()
            val simpleUrl = m.groups[3]?.value?.trim()

            val targetUrl = (paramUrl ?: simpleUrl).orEmpty().removeSurrounding("\"")
            val displayLabel = (paramLabel?.takeIf { it.isNotBlank() } ?: targetUrl)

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

        val cleanedText = sb.toString()
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()

        if (cleanedText.isEmpty()) return null

        // Recompute trimmed prefix offset for link indices
        val leadingTrim = sb.toString().indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val adjustedLinks = links.mapNotNull { link ->
            val s = (link.start - leadingTrim).coerceAtLeast(0)
            val e = (link.end - leadingTrim).coerceAtMost(cleanedText.length)
            if (s < e) link.copy(start = s, end = e) else null
        }

        return BbBlock.Text(cleanedText, adjustedLinks)
    }

    fun stripAllTags(raw: String): String {
        var result = urlTagWithParamRegex.replace(raw) { it.groups[2]?.value.orEmpty() }
        result = urlTagSimpleRegex.replace(result) { it.groups[1]?.value.orEmpty() }
        result = stripTagRegex.replace(result, "")
        result = htmlTagRegex.replace(result, "")
        return result.replace(Regex("""\n{3,}"""), "\n\n")
    }
}
