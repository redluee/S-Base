package nl.sbase.resume.pdf

import android.graphics.Paint
import android.graphics.RectF
import nl.sbase.core.text.t
import nl.sbase.resume.CvContent
import nl.sbase.resume.Entry
import nl.sbase.resume.detailRows
import nl.sbase.resume.formatPeriod
import nl.sbase.resume.toExternalHref

/** What is drawn on a page, in points from the top left. */
sealed interface Mark {
    data class Text(val text: String, val x: Float, val baseline: Float, val look: Look, val wordSpacing: Float, val width: Float) : Mark
    data class Rule(val x: Float, val top: Float, val bottom: Float, val color: Int) : Mark
    data class Photo(val box: RectF, val radius: Float) : Mark
    data class Link(val box: RectF, val url: String) : Mark
}

data class Look(val font: CvFont, val size: Float, val color: Int, val bold: Boolean = false, val underline: Boolean = false)

private data class Span(val text: String, val look: Look, val url: String? = null)

/** A piece that is never cut: it goes to the next page as a whole. [marks] are relative to its top. */
private class Piece(val height: Float, val after: Float, val marks: List<Mark>, val keepWithNext: Boolean = false)

/**
 * The layout of `frontend/src/app/resume/pdf/resume-pdf.tsx`, in the same points: two columns with a line between
 * them, entries that stay in one piece, and lines of text that break at the same words.
 */
class CvLayout(private val cv: CvContent, private val titleFont: CvFont, private val textFont: CvFont, private val hasPhoto: Boolean) {
    private val paint = newPaint()
    private val accent = 0xFF000000.toInt() or (cv.resume.accentColor.removePrefix("#").toIntOrNull(16) ?: 0x1F7BC4)
    private val titleScale = cv.resume.titleScalePct / 100f
    private val textScale = cv.resume.textScalePct / 100f
    private val side = Look(textFont, 8 * textScale, INK)

    fun pages(): List<List<Mark>> {
        val share = cv.resume.leftWidthPct
        val content = WIDTH - 2 * PADDING
        val mainWidth = content * share / 100
        val asideOuter = content - mainWidth - GAP / 2
        val asideWidth = asideOuter - GAP / 2 - LINE
        val photo = minOf(150f, (content - GAP) * (100 - share) / 100 - GAP / 2 - LINE)
        val swap = cv.resume.swapColumns
        val mainX = if (swap) PADDING + asideOuter + GAP / 2 else PADDING
        val asideX = if (swap) PADDING else PADDING + mainWidth + GAP + LINE
        val lineX = if (swap) PADDING + asideOuter - LINE / 2 else PADDING + mainWidth + GAP / 2 + LINE / 2

        val pages = mutableListOf<MutableList<Mark>>()
        val ends = mutableListOf<Float>()
        place(main(mainWidth), mainX, pages, ends)
        place(aside(asideWidth, photo), asideX, pages, ends)
        pages.forEachIndexed { index, marks ->
            val bottom = if (index < pages.lastIndex) HEIGHT - PADDING else minOf(ends[index], HEIGHT - PADDING)
            marks.add(0, Mark.Rule(lineX, PADDING, bottom, accent))
        }
        return pages
    }

    private fun place(pieces: List<Piece>, x: Float, pages: MutableList<MutableList<Mark>>, ends: MutableList<Float>) {
        val bottom = HEIGHT - PADDING + 0.01f
        var page = 0
        var y = PADDING
        fun open() {
            while (pages.size <= page) {
                pages += mutableListOf<Mark>()
                ends += PADDING
            }
        }
        open()
        pieces.forEachIndexed { index, piece ->
            var needed = piece.height
            var next = index
            while (pieces[next].keepWithNext && next < pieces.lastIndex) needed += pieces[next].after + pieces[++next].height
            if (y + needed > bottom && y > PADDING) {
                page++
                y = PADDING
                open()
            }
            pages[page] += piece.marks.map { it.movedBy(x, y) }
            y += piece.height + piece.after
            ends[page] = maxOf(ends[page], y)
        }
    }

    private fun main(width: Float): List<Piece> = buildList {
        add(Piece(34f, 0f, emptyList()))
        val name = cv.profile.fullName.ifEmpty { " " }
        val headline = cv.profile.headline
        add(text(name, Look(titleFont, 36 * titleScale, INK, bold = true), width, 1.1f, after = if (headline.isEmpty()) 26f else 12f))
        if (headline.isNotEmpty()) add(text(headline, Look(textFont, 9 * textScale, INK), width, null, after = 26f))
        if (cv.experiences.isNotEmpty()) {
            add(label(t("Ervaring"), width))
            addEntries(cv.experiences, width, 18f)
        }
        if (cv.educations.isNotEmpty()) {
            add(label(t("Opleiding"), width))
            addEntries(cv.educations, width, 0f)
        }
    }

    private fun MutableList<Piece>.addEntries(entries: List<Entry>, width: Float, afterLast: Float) =
        entries.forEachIndexed { index, entry ->
            val after = 11f + if (index == entries.lastIndex) afterLast else 0f
            val lines = entryLines(entry, width)
            val height = lines.sumOf { (it.height + it.after).toDouble() }.toFloat()
            // A text longer than a page cannot stay in one piece.
            if (height > HEIGHT - 2 * PADDING) lines.forEachIndexed { at, line -> add(if (at == lines.lastIndex) Piece(line.height, after, line.marks) else line) }
            else add(stacked(lines, after))
        }

    private fun entryLines(entry: Entry, width: Float): List<Piece> {
        val item = entry.item
        val size = 11 * titleScale
        val where = item.whereabouts(entry.kind)
        val heading = listOf(
            Span(item.title(entry.kind), Look(titleFont, size, INK, bold = true)),
            Span(if (where.isEmpty()) "" else " — $where", Look(textFont, size, INK)),
        )
        return lines(heading, width, 1.3f, after = 1.5f) +
            lines(listOf(Span(formatPeriod(item), Look(textFont, 9 * textScale, GREY))), width, null, after = if (entry.description.isEmpty()) 0f else 4f) +
            if (entry.description.isEmpty()) emptyList() else lines(listOf(Span(entry.description, Look(textFont, 9 * textScale, GREY))), width, 1.5f)
    }

    private fun aside(width: Float, photo: Float): List<Piece> = buildList {
        val profile = cv.profile
        if (hasPhoto && photo > 0) {
            val radius = if (profile.photoShape == "circle") photo / 2 else photo * 0.08f
            add(Piece(photo, 20f, listOf(Mark.Photo(RectF(0f, 0f, photo, photo), radius))))
        }
        val rows = detailRows(profile).map { (label, value) -> Pair(t(label), listOf(Span(value, side))) }
        val links = profile.links.flatMapIndexed { index, link ->
            val look = side.copy(color = accent, underline = true)
            listOfNotNull(Span(" / ", side).takeIf { index > 0 }, Span(link.label, look, toExternalHref(link.url)))
        }
        if (rows.isNotEmpty() || links.isNotEmpty()) {
            add(label(t("Persoonsgegevens"), width))
            val all = rows.map { Triple(it.first, it.second, 1f) } + if (links.isEmpty()) emptyList() else listOf(Triple(t("Online"), links, 0f))
            all.forEachIndexed { index, (label, value, after) -> add(row(label, value, width, after + if (index == all.lastIndex) 26f else 0f)) }
        }
        val sections = profile.sections.filter { it.items.isNotEmpty() }
        sections.forEachIndexed { index, section ->
            add(label(section.title.ifEmpty { t("Sectie") }, width))
            section.items.forEachIndexed { at, item ->
                add(text(item, side, width, 1.5f, after = if (at == section.items.lastIndex && index < sections.lastIndex) 26f else 0f))
            }
        }
    }

    private fun row(label: String, value: List<Span>, width: Float, after: Float): Piece {
        val labelWidth = 74 * textScale
        val name = stacked(lines(listOf(Span("$label:", side.copy(bold = true))), labelWidth - 4, 1.5f), 0f)
        val text = stacked(lines(value, width - labelWidth, 1.5f), 0f)
        return Piece(maxOf(name.height, text.height), after, name.marks + text.marks.map { it.movedBy(labelWidth, 0f) })
    }

    private fun label(text: String, width: Float): Piece =
        stacked(lines(listOf(Span(text.uppercase(), Look(titleFont, 11 * titleScale, accent, bold = true))), width, null), 3f, keepWithNext = true)

    private fun text(text: String, look: Look, width: Float, lineHeight: Float?, after: Float) =
        stacked(lines(listOf(Span(text, look)), width, lineHeight), after)

    private fun stacked(lines: List<Piece>, after: Float, keepWithNext: Boolean = false): Piece {
        var y = 0f
        val marks = lines.flatMap { line -> line.marks.map { it.movedBy(0f, y) }.also { y += line.height + line.after } }
        return Piece(y, after, marks, keepWithNext)
    }

    private fun lines(spans: List<Span>, width: Float, lineHeight: Float?, after: Float = 0f): List<Piece> {
        val paragraphs = mutableListOf(mutableListOf<Span>())
        for (span in spans) span.text.replace("\r", "").replace('\t', ' ').split('\n').forEachIndexed { index, part ->
            if (index > 0) paragraphs += mutableListOf<Span>()
            paragraphs.last() += span.copy(text = part)
        }
        val made = paragraphs.flatMap { paragraph(it, width, lineHeight) }
        return made.mapIndexed { index, line -> if (index == made.lastIndex) Piece(line.height, after, line.marks) else line }
    }

    /** A piece of a word in one look. */
    private class Part(val text: String, val span: Span, val width: Float)
    private class Token(val parts: List<Part>, val space: Float) {
        val width = parts.sumOf { it.width.toDouble() }.toFloat()
    }

    private fun tokens(spans: List<Span>): List<Token> = buildList {
        var parts = mutableListOf<Part>()
        for (span in spans) {
            span.look.applyTo(paint)
            // Measured as a whole, because letters next to a space may be set closer.
            val widths = FloatArray(span.text.length)
            paint.getTextWidths(span.text, widths)
            for (piece in Regex(" +|[^ ]+").findAll(span.text)) {
                val width = piece.range.sumOf { widths[it].toDouble() }.toFloat()
                if (piece.value[0] == ' ') {
                    add(Token(parts, width))
                    parts = mutableListOf()
                } else {
                    parts += Part(piece.value, span, width)
                }
            }
        }
        if (parts.isNotEmpty() || isEmpty()) add(Token(parts, 0f))
    }

    private fun paragraph(spans: List<Span>, width: Float, lineHeight: Float?): List<Piece> {
        val tokens = tokens(spans)
        val metrics = spans.map { it.look }.distinct().map { look ->
            look.applyTo(paint)
            paint.fontMetrics.let { Triple(-it.ascent, it.descent, it.leading) }
        }
        val ascent = metrics.maxOf { it.first }
        val height = lineHeight?.let { it * spans.maxOf { span -> span.look.size } } ?: metrics.maxOf { it.first + it.second + it.third }
        val starts = lineStarts(tokens.map { Word(it.width, it.space) }, width)
        return starts.mapIndexed { index, start ->
            val words = tokens.subList(start, starts.getOrElse(index + 1) { tokens.size })
            Piece(height, 0f, line(words, width, ascent, height))
        }
    }

    private fun line(words: List<Token>, width: Float, ascent: Float, height: Float): List<Mark> {
        val spaces = words.dropLast(1).sumOf { it.space.toDouble() }.toFloat()
        val natural = words.sumOf { it.width.toDouble() }.toFloat() + spaces
        // A line that is a little too long gets narrower spaces.
        val squeeze = if (natural > width && spaces > 0) ((width - natural) / (words.size - 1)).coerceAtLeast(-spaces / 3 / (words.size - 1)) else 0f
        val marks = mutableListOf<Mark>()
        var x = 0f
        var open: Mark.Text? = null
        var gap = 0f
        fun close() {
            open?.let { marks += it }
            open = null
        }
        var url: String? = null
        for (word in words) {
            for (part in word.parts) {
                val current = open
                if (current != null && current.look == part.span.look && url == part.span.url) {
                    open = current.copy(text = current.text + (if (gap > 0) " " else "") + part.text, width = x + part.width - current.x)
                } else {
                    close()
                    url = part.span.url
                    open = Mark.Text(part.text, x, ascent, part.span.look, squeeze, part.width)
                }
                if (part.span.url != null) marks += Mark.Link(RectF(x, 0f, x + part.width, height), part.span.url)
                x += part.width
                gap = 0f
            }
            gap = word.space + squeeze
            x += gap
        }
        close()
        return marks
    }

    private fun Mark.movedBy(dx: Float, dy: Float): Mark = when (this) {
        is Mark.Text -> copy(x = x + dx, baseline = baseline + dy)
        is Mark.Rule -> copy(x = x + dx, top = top + dy, bottom = bottom + dy)
        is Mark.Photo -> copy(box = RectF(box).apply { offset(dx, dy) })
        is Mark.Link -> copy(box = RectF(box).apply { offset(dx, dy) })
    }

    companion object {
        /** A4 in points. */
        const val WIDTH = 595.28f
        const val HEIGHT = 841.89f
        const val PADDING = 40f
        const val GAP = 22f
        const val LINE = 0.75f
        private const val INK = 0xFF111111.toInt()
        private const val GREY = 0xFF6B6B6B.toInt()

        fun newPaint() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { hinting = Paint.HINTING_OFF }
    }
}

fun Look.applyTo(paint: Paint) {
    font.applyTo(paint, bold)
    paint.textSize = size
    paint.color = color
    paint.wordSpacing = 0f
}
