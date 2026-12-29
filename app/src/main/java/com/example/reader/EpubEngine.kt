package com.example.reader

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.util.zip.ZipFile

data class EpubMetadata(
    val title: String,
    val author: String,
    val publisher: String? = null,
    val language: String? = null,
    val year: String? = null,
    val coverFilePath: String? = null
)

data class EpubTocItem(
    val title: String,
    val chapterIndex: Int
)

enum class TextBlockKind {
    HEADING_1,
    HEADING_2,
    PARAGRAPH,
    BLOCKQUOTE,
    LIST_ITEM,
    SCENE_BREAK
}

data class StyledSpanRange(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false
)

data class ReaderBlock(
    val kind: TextBlockKind,
    val text: String,
    val spans: List<StyledSpanRange> = emptyList()
)

data class EpubChapter(
    val index: Int,
    val title: String,
    val href: String,
    val blocks: List<ReaderBlock>
)

data class ParsedEpubBook(
    val metadata: EpubMetadata,
    val toc: List<EpubTocItem>,
    val chapters: List<EpubChapter>
)

data class BookSearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val blockIndex: Int,
    val snippet: String
)

/**
 * Pure Kotlin EPUB 2/3 & Plain-Text parser using ZipFile + XmlPullParser.
 * Zero native dependencies; preserves headings, blockquotes, lists, bold/italic spans,
 * table of contents (NCX / EPUB3 Nav), and extracts cover artwork to local cache.
 */
object EpubEngine {

    suspend fun extractMetadataAndCover(context: Context, epubFile: File): EpubMetadata =
        withContext(Dispatchers.IO) {
            if (epubFile.extension.equals("txt", ignoreCase = true)) {
                return@withContext EpubMetadata(
                    title = epubFile.nameWithoutExtension.replace('_', ' '),
                    author = "Local Text Document"
                )
            }
            runCatching {
                ZipFile(epubFile).use { zip ->
                    val opfPath = findOpfPath(zip)
                    val opfDir = opfPath.substringBeforeLast('/', "")
                    val opfText = readZipText(zip, opfPath)
                    val parsedOpf = parseOpf(opfText, opfDir)
                    val coverPath = parsedOpf.coverHref?.let { href ->
                        extractCoverImage(context, zip, href, epubFile.nameWithoutExtension)
                    }
                    EpubMetadata(
                        title = parsedOpf.title.ifBlank { epubFile.nameWithoutExtension },
                        author = parsedOpf.author.ifBlank { "Unknown Author" },
                        publisher = parsedOpf.publisher,
                        language = parsedOpf.language,
                        year = parsedOpf.date?.take(4),
                        coverFilePath = coverPath
                    )
                }
            }.getOrElse {
                EpubMetadata(
                    title = epubFile.nameWithoutExtension.replace('_', ' '),
                    author = "Unknown Author"
                )
            }
        }

    suspend fun loadBook(context: Context, file: File): ParsedEpubBook =
        withContext(Dispatchers.IO) {
            if (file.extension.equals("txt", ignoreCase = true)) {
                return@withContext loadPlainTextBook(file)
            }
            ZipFile(file).use { zip ->
                val opfPath = findOpfPath(zip)
                val opfDir = opfPath.substringBeforeLast('/', "")
                val opfText = readZipText(zip, opfPath)
                val opf = parseOpf(opfText, opfDir)

                val coverPath = opf.coverHref?.let {
                    extractCoverImage(context, zip, it, file.nameWithoutExtension)
                }

                val tocHrefMap = mutableMapOf<String, String>()
                if (opf.ncxHref != null) {
                    val ncxText = readZipText(zip, opf.ncxHref)
                    parseNcxToc(ncxText, opf.ncxHref.substringBeforeLast('/', ""), tocHrefMap)
                }
                if (tocHrefMap.isEmpty() && opf.navHref != null) {
                    val navText = readZipText(zip, opf.navHref)
                    parseNavXhtmlToc(navText, opf.navHref.substringBeforeLast('/', ""), tocHrefMap)
                }

                val chapters = mutableListOf<EpubChapter>()
                val tocItems = mutableListOf<EpubTocItem>()

                val spineEntries = opf.spineHrefs.ifEmpty {
                    zip.entries().toList()
                        .map { it.name }
                        .filter {
                            it.endsWith(".xhtml", true) ||
                                it.endsWith(".html", true) ||
                                it.endsWith(".htm", true)
                        }
                        .sorted()
                }

                spineEntries.forEachIndexed { idx, href ->
                    val rawHtml = readZipText(zip, href)
                    if (rawHtml.isNotBlank()) {
                        val parsed = parseXhtmlToBlocks(rawHtml)
                        if (parsed.blocks.isNotEmpty()) {
                            val chapterIdx = chapters.size
                            val normalizedHref = href.substringBefore('#')
                            val tocTitle = tocHrefMap[normalizedHref]
                                ?: tocHrefMap[normalizedHref.substringAfterLast('/')]
                                ?: parsed.title
                                ?: "Section ${chapterIdx + 1}"

                            chapters.add(
                                EpubChapter(
                                    index = chapterIdx,
                                    title = tocTitle,
                                    href = normalizedHref,
                                    blocks = parsed.blocks
                                )
                            )
                            tocItems.add(EpubTocItem(title = tocTitle, chapterIndex = chapterIdx))
                        }
                    }
                }

                if (chapters.isEmpty()) {
                    chapters.add(
                        EpubChapter(
                            index = 0,
                            title = opf.title.ifBlank { "Document" },
                            href = "",
                            blocks = listOf(
                                ReaderBlock(
                                    TextBlockKind.PARAGRAPH,
                                    "No readable text sections were found inside this EPUB archive."
                                )
                            )
                        )
                    )
                    tocItems.add(EpubTocItem(title = "Document", chapterIndex = 0))
                }

                ParsedEpubBook(
                    metadata = EpubMetadata(
                        title = opf.title.ifBlank { file.nameWithoutExtension },
                        author = opf.author.ifBlank { "Unknown Author" },
                        publisher = opf.publisher,
                        language = opf.language,
                        year = opf.date?.take(4),
                        coverFilePath = coverPath
                    ),
                    toc = tocItems,
                    chapters = chapters
                )
            }
        }

    private fun loadPlainTextBook(file: File): ParsedEpubBook {
        val raw = file.readText(Charsets.UTF_8)
        val paragraphs = raw.split(Regex("\\r?\\n\\s*\\r?\\n"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .map { ReaderBlock(TextBlockKind.PARAGRAPH, it) }

        val chunkSize = 40
        val chapters = paragraphs.chunked(chunkSize).mapIndexed { index, blocks ->
            EpubChapter(
                index = index,
                title = "Part ${index + 1}",
                href = "part_$index",
                blocks = blocks
            )
        }.ifEmpty {
            listOf(EpubChapter(0, "Document", "part_0", listOf(ReaderBlock(TextBlockKind.PARAGRAPH, raw))))
        }

        return ParsedEpubBook(
            metadata = EpubMetadata(
                title = file.nameWithoutExtension.replace('_', ' '),
                author = "Plain Text"
            ),
            toc = chapters.map { EpubTocItem(it.title, it.index) },
            chapters = chapters
        )
    }

    /**
     * Discrete E-Ink pagination: partitions a chapter's blocks into screen-fitted pages
     * based on available viewport width, height, font size, and line height so every
     * Volume Button press flips cleanly to the exact next page with zero scroll blur.
     */
    fun paginateChapter(
        blocks: List<ReaderBlock>,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        fontSizeSp: Float,
        lineHeightMultiplier: Float,
        horizontalMarginDp: Int,
        verticalMarginDp: Int = 18,
        paragraphSpacingDp: Int = 12,
        letterSpacingSp: Float = 0f
    ): List<List<ReaderBlock>> {
        if (blocks.isEmpty()) return listOf(emptyList())

        val usableWidth = (viewportWidthDp - horizontalMarginDp * 2f).coerceAtLeast(160f)
        val usableHeight = (viewportHeightDp - verticalMarginDp * 2f - 8f).coerceAtLeast(200f)
        val avgCharWidth = (fontSizeSp * 0.52f + letterSpacingSp.coerceAtLeast(-0.3f)).coerceAtLeast(5f)
        val charsPerLine = (usableWidth / avgCharWidth).toInt().coerceAtLeast(18)
        val lineHeightDp = fontSizeSp * lineHeightMultiplier
        val maxLinesPerPage = (usableHeight / lineHeightDp).toInt().coerceAtLeast(6)
        val baseParaGapLines = (paragraphSpacingDp / lineHeightDp).coerceIn(0.25f, 2.2f)

        val pages = mutableListOf<MutableList<ReaderBlock>>()
        var currentPage = mutableListOf<ReaderBlock>()
        var usedLines = 0f

        fun flushPage() {
            if (currentPage.isNotEmpty()) {
                pages.add(currentPage)
                currentPage = mutableListOf()
                usedLines = 0f
            }
        }

        for (block in blocks) {
            if (block.kind == TextBlockKind.SCENE_BREAK) {
                if (usedLines + 2f > maxLinesPerPage) flushPage()
                currentPage.add(block)
                usedLines += 1.6f
                continue
            }

            val blockScale = when (block.kind) {
                TextBlockKind.HEADING_1 -> 1.45f
                TextBlockKind.HEADING_2 -> 1.25f
                TextBlockKind.BLOCKQUOTE -> 1.1f
                else -> 1f
            }
            val effectiveCharsPerLine = (charsPerLine / blockScale).toInt().coerceAtLeast(14)
            val paragraphGapLines = when (block.kind) {
                TextBlockKind.HEADING_1, TextBlockKind.HEADING_2 -> baseParaGapLines + 0.6f
                TextBlockKind.BLOCKQUOTE -> baseParaGapLines + 0.4f
                else -> baseParaGapLines
            }

            // If a single long paragraph exceeds the remaining page space, split cleanly at sentence/word boundaries
            val estimatedLines = ((block.text.length.toFloat() / effectiveCharsPerLine)
                .coerceAtLeast(1f) * blockScale) + paragraphGapLines

            if (usedLines > 0f && usedLines + estimatedLines > maxLinesPerPage) {
                // Keep headings attached to the next paragraph when near bottom
                if (block.kind == TextBlockKind.HEADING_1 || block.kind == TextBlockKind.HEADING_2) {
                    flushPage()
                    currentPage.add(block)
                    usedLines += estimatedLines
                    continue
                }

                // If the block itself fits on a fresh page, start fresh page
                if (estimatedLines <= maxLinesPerPage) {
                    flushPage()
                    currentPage.add(block)
                    usedLines += estimatedLines
                    continue
                }

                // Very long paragraph: split across pages on word boundaries
                var remainingText = block.text
                var offset = 0
                while (remainingText.isNotEmpty()) {
                    val linesAvailable = (maxLinesPerPage - usedLines - 0.5f).coerceAtLeast(3f)
                    val maxChars = (linesAvailable * effectiveCharsPerLine).toInt().coerceAtLeast(120)
                    if (remainingText.length <= maxChars) {
                        val subSpans = sliceSpans(block.spans, offset, offset + remainingText.length)
                        currentPage.add(block.copy(text = remainingText, spans = subSpans))
                        usedLines += (remainingText.length.toFloat() / effectiveCharsPerLine) + paragraphGapLines
                        remainingText = ""
                    } else {
                        val cutIdx = findCleanCut(remainingText, maxChars)
                        val chunk = remainingText.substring(0, cutIdx).trimEnd()
                        val subSpans = sliceSpans(block.spans, offset, offset + chunk.length)
                        currentPage.add(block.copy(text = chunk, spans = subSpans))
                        flushPage()
                        val nextStart = remainingText.substring(cutIdx).trimStart()
                        offset += (remainingText.length - nextStart.length)
                        remainingText = nextStart
                    }
                }
            } else {
                currentPage.add(block)
                usedLines += estimatedLines
            }
        }

        flushPage()
        return pages.ifEmpty { listOf(emptyList()) }
    }

    fun searchInBook(book: ParsedEpubBook, query: String): List<BookSearchHit> {
        val needle = query.trim()
        if (needle.length < 2) return emptyList()
        val hits = mutableListOf<BookSearchHit>()
        for (chapter in book.chapters) {
            chapter.blocks.forEachIndexed { blockIdx, block ->
                val pos = block.text.indexOf(needle, ignoreCase = true)
                if (pos >= 0) {
                    val start = (pos - 36).coerceAtLeast(0)
                    val end = (pos + needle.length + 54).coerceAtMost(block.text.length)
                    val prefix = if (start > 0) "…" else ""
                    val suffix = if (end < block.text.length) "…" else ""
                    hits.add(
                        BookSearchHit(
                            chapterIndex = chapter.index,
                            chapterTitle = chapter.title,
                            blockIndex = blockIdx,
                            snippet = prefix + block.text.substring(start, end) + suffix
                        )
                    )
                    if (hits.size >= 60) return hits
                }
            }
        }
        return hits
    }

    private fun findCleanCut(text: String, maxChars: Int): Int {
        val clamped = maxChars.coerceAtMost(text.length)
        // Prefer sentence break near end
        val sentenceIdx = text.lastIndexOf(". ", clamped)
        if (sentenceIdx > clamped * 0.65) return sentenceIdx + 1
        val spaceIdx = text.lastIndexOf(' ', clamped)
        return if (spaceIdx > clamped * 0.4) spaceIdx else clamped
    }

    private fun sliceSpans(
        spans: List<StyledSpanRange>,
        start: Int,
        end: Int
    ): List<StyledSpanRange> {
        if (spans.isEmpty()) return emptyList()
        return spans.mapNotNull { s ->
            val clippedStart = maxOf(s.start, start) - start
            val clippedEnd = minOf(s.end, end) - start
            if (clippedEnd > clippedStart) {
                s.copy(start = clippedStart, end = clippedEnd)
            } else null
        }
    }

    private data class OpfData(
        val title: String,
        val author: String,
        val publisher: String?,
        val language: String?,
        val date: String?,
        val spineHrefs: List<String>,
        val coverHref: String?,
        val ncxHref: String?,
        val navHref: String?
    )

    private fun findOpfPath(zip: ZipFile): String {
        val containerXml = readZipText(zip, "META-INF/container.xml")
        if (containerXml.isNotBlank()) {
            val match = Regex("""full-path\s*=\s*["']([^"']+)["']""").find(containerXml)
            if (match != null) return match.groupValues[1]
        }
        return zip.entries().toList().firstOrNull { it.name.endsWith(".opf", ignoreCase = true) }?.name
            ?: "content.opf"
    }

    private fun resolvePath(baseDir: String, href: String): String {
        val cleanHref = href.substringBefore('#').removePrefix("./")
        return if (baseDir.isEmpty()) cleanHref else "$baseDir/$cleanHref"
    }

    private fun parseOpf(opfXml: String, opfDir: String): OpfData {
        var title = ""
        var author = ""
        var publisher: String? = null
        var language: String? = null
        var date: String? = null
        var coverMetaId: String? = null
        var coverHref: String? = null
        var ncxHref: String? = null
        var navHref: String? = null
        val manifestMap = mutableMapOf<String, String>()
        val spineIdRefs = mutableListOf<String>()

        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(opfXml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = parser.name.substringAfter(':').lowercase()
                    when (tag) {
                        "title" -> if (title.isBlank()) title = parser.nextText().trim()
                        "creator" -> if (author.isBlank()) author = parser.nextText().trim()
                        "publisher" -> if (publisher.isNullOrBlank()) publisher = parser.nextText().trim()
                        "language" -> if (language.isNullOrBlank()) language = parser.nextText().trim()
                        "date" -> if (date.isNullOrBlank()) date = parser.nextText().trim()
                        "meta" -> {
                            val name = parser.getAttributeValue(null, "name")
                            val content = parser.getAttributeValue(null, "content")
                            if (name.equals("cover", ignoreCase = true) && !content.isNullOrBlank()) {
                                coverMetaId = content
                            }
                        }
                        "item" -> {
                            val id = parser.getAttributeValue(null, "id").orEmpty()
                            val href = parser.getAttributeValue(null, "href").orEmpty()
                            val mediaType = parser.getAttributeValue(null, "media-type").orEmpty()
                            val props = parser.getAttributeValue(null, "properties").orEmpty()
                            if (id.isNotBlank() && href.isNotBlank()) {
                                val resolved = resolvePath(opfDir, href)
                                manifestMap[id] = resolved
                                if (mediaType.contains("dtbncx", true) || href.endsWith(".ncx", true)) {
                                    ncxHref = resolved
                                }
                                if (props.contains("nav", true)) {
                                    navHref = resolved
                                }
                                if (props.contains("cover-image", true) ||
                                    (id.contains("cover", true) && mediaType.startsWith("image/"))
                                ) {
                                    if (coverHref == null) coverHref = resolved
                                }
                            }
                        }
                        "itemref" -> {
                            val idref = parser.getAttributeValue(null, "idref")
                            if (!idref.isNullOrBlank()) spineIdRefs.add(idref)
                        }
                    }
                }
                event = parser.next()
            }
        }

        if (coverHref == null && coverMetaId != null) {
            coverHref = manifestMap[coverMetaId]
        }

        val spineHrefs = spineIdRefs.mapNotNull { manifestMap[it] }
        return OpfData(
            title = decodeEntities(title),
            author = decodeEntities(author),
            publisher = publisher?.let { decodeEntities(it) },
            language = language,
            date = date,
            spineHrefs = spineHrefs,
            coverHref = coverHref,
            ncxHref = ncxHref,
            navHref = navHref
        )
    }

    private fun parseNcxToc(ncxXml: String, baseDir: String, out: MutableMap<String, String>) {
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(ncxXml))
            var currentLabel = ""
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = parser.name.substringAfter(':').lowercase()
                    when (tag) {
                        "text" -> currentLabel = parser.nextText().trim()
                        "content" -> {
                            val src = parser.getAttributeValue(null, "src").orEmpty()
                            if (src.isNotBlank() && currentLabel.isNotBlank()) {
                                val resolved = resolvePath(baseDir, src)
                                out.putIfAbsent(resolved, decodeEntities(currentLabel))
                                out.putIfAbsent(resolved.substringAfterLast('/'), decodeEntities(currentLabel))
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
    }

    private fun parseNavXhtmlToc(navHtml: String, baseDir: String, out: MutableMap<String, String>) {
        val linkRegex = Regex("""<a[^>]+href=["']([^"']+)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        linkRegex.findAll(navHtml).forEach { m ->
            val href = resolvePath(baseDir, m.groupValues[1])
            val label = decodeEntities(m.groupValues[2].replace(Regex("<[^>]+>"), "").trim())
            if (label.isNotBlank()) {
                out.putIfAbsent(href, label)
                out.putIfAbsent(href.substringAfterLast('/'), label)
            }
        }
    }

    private data class ParsedChapterContent(
        val title: String?,
        val blocks: List<ReaderBlock>
    )

    private fun parseXhtmlToBlocks(rawHtml: String): ParsedChapterContent {
        val titleMatch = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(rawHtml)
        val docTitle = titleMatch?.groupValues?.get(1)?.let { decodeEntities(it).trim() }?.takeIf { it.isNotBlank() }

        var body = Regex("""<body[^>]*>(.*?)</body>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(rawHtml)?.groupValues?.get(1) ?: rawHtml

        // Strip script and style tags cleanly
        body = body
            .replace(Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<hr[^>]*/?>""", RegexOption.IGNORE_CASE), "\n[[SCENE_BREAK]]\n")
            .replace(Regex("""<br[^>]*/?>""", RegexOption.IGNORE_CASE), "\n")

        val blockRegex = Regex(
            """<(h1|h2|h3|h4|p|blockquote|li)(?:\s[^>]*)?>(.*?)</\1>|\[\[SCENE_BREAK\]\]""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        val blocks = mutableListOf<ReaderBlock>()
        var headingTitle: String? = null

        val matches = blockRegex.findAll(body).toList()
        if (matches.isNotEmpty()) {
            for (m in matches) {
                if (m.value == "[[SCENE_BREAK]]") {
                    blocks.add(ReaderBlock(TextBlockKind.SCENE_BREAK, "• • •"))
                    continue
                }
                val tag = m.groupValues[1].lowercase()
                val innerHtml = m.groupValues[2]
                val (plain, spans) = extractInlineStyledText(innerHtml)
                if (plain.isBlank()) continue

                val kind = when (tag) {
                    "h1" -> {
                        if (headingTitle == null) headingTitle = plain
                        TextBlockKind.HEADING_1
                    }
                    "h2", "h3", "h4" -> {
                        if (headingTitle == null) headingTitle = plain
                        TextBlockKind.HEADING_2
                    }
                    "blockquote" -> TextBlockKind.BLOCKQUOTE
                    "li" -> TextBlockKind.LIST_ITEM
                    else -> TextBlockKind.PARAGRAPH
                }
                blocks.add(ReaderBlock(kind = kind, text = plain, spans = spans))
            }
        } else {
            // Fallback for div-based EPUBs
            val cleaned = decodeEntities(body.replace(Regex("<[^>]+>"), "\n"))
            cleaned.split(Regex("\\n+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { blocks.add(ReaderBlock(TextBlockKind.PARAGRAPH, it)) }
        }

        return ParsedChapterContent(
            title = headingTitle ?: docTitle,
            blocks = blocks
        )
    }

    private fun extractInlineStyledText(html: String): Pair<String, List<StyledSpanRange>> {
        val sb = StringBuilder()
        val spans = mutableListOf<StyledSpanRange>()
        var boldDepth = 0
        var italicDepth = 0
        var boldStart = -1
        var italicStart = -1

        val tokenRegex = Regex("""<(/?)(strong|b|em|i)(?:\s[^>]*)?>|<[^>]+>|[^<]+""", RegexOption.IGNORE_CASE)
        tokenRegex.findAll(html).forEach { token ->
            val raw = token.value
            if (raw.startsWith("<")) {
                val isClose = token.groupValues[1] == "/"
                val styleTag = token.groupValues[2].lowercase()
                when (styleTag) {
                    "strong", "b" -> {
                        if (!isClose) {
                            if (boldDepth == 0) boldStart = sb.length
                            boldDepth++
                        } else if (boldDepth > 0) {
                            boldDepth--
                            if (boldDepth == 0 && boldStart in 0 until sb.length) {
                                spans.add(StyledSpanRange(boldStart, sb.length, bold = true))
                                boldStart = -1
                            }
                        }
                    }
                    "em", "i" -> {
                        if (!isClose) {
                            if (italicDepth == 0) italicStart = sb.length
                            italicDepth++
                        } else if (italicDepth > 0) {
                            italicDepth--
                            if (italicDepth == 0 && italicStart in 0 until sb.length) {
                                spans.add(StyledSpanRange(italicStart, sb.length, italic = true))
                                italicStart = -1
                            }
                        }
                    }
                }
            } else {
                val decoded = decodeEntities(raw).replace(Regex("[\\t\\r\\n]+"), " ")
                sb.append(decoded)
            }
        }

        val collapsed = sb.toString().replace(Regex(" {2,}"), " ").trim()
        // Re-clamp spans safely within collapsed text bounds
        val safeSpans = spans.mapNotNull { s ->
            val a = s.start.coerceIn(0, collapsed.length)
            val b = s.end.coerceIn(0, collapsed.length)
            if (b > a) s.copy(start = a, end = b) else null
        }
        return collapsed to safeSpans
    }

    private fun decodeEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace(Regex("&#(\\d+);")) { m ->
                m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
            }
            .replace(Regex("&#x([0-9a-fA-F]+);")) { m ->
                m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: ""
            }
    }

    private fun readZipText(zip: ZipFile, path: String): String {
        val entry = zip.getEntry(path)
            ?: zip.getEntry(path.removePrefix("/"))
            ?: zip.entries().toList().firstOrNull { it.name.equals(path, ignoreCase = true) }
            ?: return ""
        return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun extractCoverImage(
        context: Context,
        zip: ZipFile,
        coverHref: String,
        slug: String
    ): String? {
        return runCatching {
            val entry = zip.getEntry(coverHref)
                ?: zip.entries().toList().firstOrNull { it.name.equals(coverHref, ignoreCase = true) }
                ?: return null
            val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
            val ext = coverHref.substringAfterLast('.', "jpg").lowercase()
            val outFile = File(coversDir, "${slug}_cover.$ext")
            zip.getInputStream(entry).use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            outFile.absolutePath
        }.getOrNull()
    }
}
