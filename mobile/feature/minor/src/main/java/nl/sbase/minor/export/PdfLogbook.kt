package nl.sbase.minor.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.OutputStream
import nl.sbase.minor.LearningOutcome
import nl.sbase.minor.NOT_RATED
import nl.sbase.minor.SPRINT_NUMBERS
import nl.sbase.minor.SprintFull

// The content and layout of frontend/src/app/minor/pdf/.

internal const val PAGE_WIDTH = 595
internal const val PAGE_HEIGHT = 842
private const val SIDE = 20f
private const val TOP = 18f
private const val BOTTOM = PAGE_HEIGHT - 20f
private const val WIDTH = PAGE_WIDTH - 2 * SIDE

private val BORDER = Color.parseColor("#D3D3D3")
private val CARMINE = Color.parseColor("#C00000")
private val DARK = Color.parseColor("#1A1A1A")

/** Where pages are drawn on. */
internal interface Pages {
    fun next(): Canvas
    fun finish()
}

internal fun writePdfLogbook(sprints: List<SprintFull>, portfolioUrl: String?, out: OutputStream) {
    val document = PdfDocument()
    var page: PdfDocument.Page? = null
    var count = 0
    drawLogbook(sprints, portfolioUrl, object : Pages {
        override fun next(): Canvas {
            page?.let(document::finishPage)
            count++
            return document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, count).create()).also { page = it }.canvas
        }

        override fun finish() {
            page?.let(document::finishPage)
        }
    })
    document.writeTo(out)
    document.close()
}

internal fun drawLogbook(sprints: List<SprintFull>, portfolioUrl: String?, pages: Pages) {
    Sheets(pages).apply {
        dashboard(sprints, portfolioUrl)
        for (number in SPRINT_NUMBERS) sprint(number, sprintWithNumber(sprints, number))
    }
    pages.finish()
}

private data class Look(val size: Float = 7f, val bold: Boolean = false, val color: Int = Color.BLACK, val center: Boolean = false, val italic: Boolean = false, val underline: Boolean = false)
private class Box(val text: String, val look: Look = Look(), val fill: Int? = null)

private class Theme(val banner: Int, val section: Int, val cell: Int, val head: Int)

private val ODD = Theme(Color.parseColor("#E6302B"), Color.parseColor("#FACAC9"), Color.parseColor("#FDF0F0"), Color.parseColor("#FDF0F0"))
private val EVEN = Theme(Color.parseColor("#00A1E1"), Color.parseColor("#B0DEF0"), Color.parseColor("#EDF7FD"), Color.parseColor("#B0DEF0"))

private class Sheets(private val pages: Pages) {
    private lateinit var canvas: Canvas
    private var y = TOP
    private val fill = Paint()
    private val line = Paint().apply {
        color = BORDER
        strokeWidth = 0.5f
        style = Paint.Style.STROKE
    }

    private fun page() {
        canvas = pages.next()
        canvas.drawColor(Color.WHITE)
        y = TOP
    }

    private fun layout(text: String, look: Look, width: Float): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = look.size
            color = look.color
            isUnderlineText = look.underline
            typeface = Typeface.create(Typeface.SANS_SERIF, when {
                look.bold -> Typeface.BOLD
                look.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            })
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(1))
            .setAlignment(if (look.center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).setLineSpacing(0f, 1.08f).build()
    }

    private fun draw(layout: StaticLayout, x: Float, top: Float, from: Int = 0, to: Int = layout.lineCount) {
        if (to <= from) return
        canvas.save()
        canvas.clipRect(x - 1, top, x + layout.width + 1, top + layout.getLineBottom(to - 1) - layout.getLineTop(from))
        canvas.translate(x, top - layout.getLineTop(from))
        layout.draw(canvas)
        canvas.restore()
    }

    private fun rect(x: Float, top: Float, width: Float, height: Float, color: Int) {
        fill.color = color
        canvas.drawRect(x, top, x + width, top + height, fill)
    }

    /** One row. What does not fit goes on with the next page, between two lines of text. */
    private fun row(shares: List<Float>, boxes: List<Box>, background: Int? = null, min: Float = 0f, padding: Float = 2.5f) {
        val layouts = boxes.mapIndexed { index, box -> layout(box.text, box.look, WIDTH * shares[index] - 8f) }
        val from = IntArray(boxes.size)
        val whole = layouts.maxOf { it.height } + 2 * padding
        if (whole <= BOTTOM - TOP && y + maxOf(whole, min) > BOTTOM) page()
        do {
            val space = BOTTOM - y - 2 * padding
            val to = IntArray(boxes.size) { index ->
                val layout = layouts[index]
                var last = from[index]
                while (last < layout.lineCount && layout.getLineBottom(last) - layout.getLineTop(from[index]) <= space) last++
                last
            }
            if (layouts.indices.all { to[it] == from[it] } && y > TOP) {
                page()
                continue
            }
            val text = layouts.indices.maxOf { if (to[it] > from[it]) layouts[it].getLineBottom(to[it] - 1) - layouts[it].getLineTop(from[it]) else 0 }
            val height = minOf(maxOf(text + 2 * padding, min), BOTTOM - y)
            var x = SIDE
            boxes.forEachIndexed { index, box ->
                val width = WIDTH * shares[index]
                (box.fill ?: background)?.let { rect(x, y, width, height, it) }
                canvas.drawRect(x, y, x + width, y + height, line)
                val used = if (to[index] > from[index]) layouts[index].getLineBottom(to[index] - 1) - layouts[index].getLineTop(from[index]) else 0
                draw(layouts[index], x + 4f, y + (height - used) / 2, from[index], to[index])
                x += width
            }
            y += height
            to.copyInto(from)
            if (layouts.indices.any { from[it] < layouts[it].lineCount }) page() else break
        } while (true)
    }

    private fun section(title: String, theme: Theme, aside: String? = null) {
        if (y > TOP + 30) y += 4f
        if (y + 60 > BOTTOM) page()
        val layout = layout(title, Look(8.5f, true, DARK), WIDTH - 12)
        val height = layout.height + 6f
        rect(SIDE, y, WIDTH, height, theme.section)
        canvas.drawRect(SIDE, y, SIDE + WIDTH, y + height, line)
        draw(layout, SIDE + 6, y + 3)
        if (aside != null) {
            val right = layout(aside, Look(8f, true, Color.parseColor("#00A86B")), WIDTH / 2)
            draw(right, SIDE + WIDTH - 6 - right.getLineWidth(0), y + 3)
        }
        y += height
    }

    fun dashboard(sprints: List<SprintFull>, portfolioUrl: String?) {
        page()
        val title = layout("Voortgangsmatrix & Dashboard", Look(13f, true, DARK), WIDTH)
        draw(title, SIDE, y)
        y += title.height + 2
        val subtitle = layout("Integraal Sprint Logboek - Beoordelingsmatrix", Look(7.5f, color = Color.parseColor("#666666")), WIDTH)
        draw(subtitle, SIDE, y)
        y += subtitle.height + 12

        val shares = listOf(0.14f, 0.065f, 0.095f) + List(8) { 0.0875f }
        val levels = levelGrid(sprints)
        val bold = Look(8f, true)
        val middle = bold.copy(center = true)
        val head = Look(8f, true, Color.WHITE)
        row(
            shares,
            listOf(Box("LU", head), Box("Doel", head.copy(center = true)), Box("Behaald", head.copy(center = true))) +
                SPRINT_NUMBERS.map { Box("Sprint $it", Look(7.5f, true, Color.parseColor("#00E3A4"), center = true, underline = true)) },
            CARMINE, padding = 4f,
        )
        for (outcome in LearningOutcome.entries) row(
            shares,
            listOf(
                Box(outcome.label, bold), Box("${outcome.target}", middle),
                Box("${SPRINT_NUMBERS.count { levels[it]!![outcome.number] == "V" }}", middle),
            ) + SPRINT_NUMBERS.map { Box(levels[it]!![outcome.number] ?: NOT_RATED, Look(8f, center = true)) },
        )
        val totals = SPRINT_NUMBERS.map { number -> levels[number]!!.values.count { it == "V" } }
        row(
            shares,
            listOf(Box("Totaal", bold), Box("${LearningOutcome.entries.sumOf { it.target }}", middle), Box("${totals.sum()}", middle)) + totals.map { Box("$it", middle) },
        )
        y += 8
        val portfolio = portfolioUrl?.ifEmpty { null }
        row(
            listOf(0.2f, 0.8f),
            listOf(
                Box("Portfolio", head, CARMINE),
                Box(portfolio ?: NO_PORTFOLIO, if (portfolio != null) Look(8f) else Look(8f, color = Color.parseColor("#999999"), italic = true)),
            ),
            padding = 5f,
        )
    }

    private fun table(shares: List<Float>, heads: List<String>, rows: List<List<String>>, theme: Theme, min: Float, centered: Set<Int> = emptySet(), bold: Int = -1) {
        row(shares, heads.mapIndexed { index, text -> Box(text, Look(7.5f, true, center = index in centered)) }, theme.head, padding = 3f)
        for (texts in rows) row(
            shares, texts.mapIndexed { index, text -> Box(text, Look(if (index == bold) 7.5f else 7f, index == bold, center = index in centered)) }, theme.cell, min,
        )
    }

    fun sprint(number: Int, sprint: SprintFull?) {
        page()
        val theme = if (number % 2 == 0) EVEN else ODD
        rect(SIDE, y, WIDTH, 18f, theme.banner)
        val banner = layout("SPRINT $number", Look(11f, true, Color.WHITE, center = true), WIDTH)
        draw(banner, SIDE, y + (18f - banner.height) / 2)
        y += 22f

        section("1. PLANNING (User Stories)", theme, "Plannen met je plannings Agent")
        val stories = sprint?.stories.orEmpty().ifEmpty { listOf(null) }
        table(
            listOf(0.134f, 0.2887f, 0.2887f, 0.2886f), listOf("Story", "Story Omschrijving", "Acceptatie Criteria", "Kwaliteitscriteria"),
            stories.map { listOf(it?.storyTypeCode?.ifEmpty { null } ?: "US", describe(it), acceptance(it), quality(it)) }, theme, 28f, setOf(0),
        )

        section("2. FEEDBACK (Ontvangen van anderen)", theme)
        val feedback = sprint?.feedback.orEmpty()
        table(
            listOf(0.134f, 0.2f, 0.375f, 0.291f), listOf("Datum", "Van wie", "Feedback", "Jouw actie"),
            feedback.map { listOf(it.date, it.fromWhom, it.feedback, it.action) } + List((3 - feedback.size).coerceAtLeast(0)) { List(4) { "" } }, theme, 14f,
        )

        section("3. ZELFEVALUATIE (Mastery)", theme)
        table(
            listOf(0.134f, 0.2875f, 0.1f, 0.4785f), listOf("LU", "Leeruitkomst", "Niveau", "Argumentatie en bewijs"),
            LearningOutcome.entries.map { listOf("LU ${it.number}", it.text, levelOf(sprint, it.number), argumentationOf(sprint, it.number)) }, theme, 14f, setOf(0, 2), 2,
        )

        section("4. REFLECTIE", theme)
        val reflection = sprint?.reflection
        table(
            listOf(0.134f, 0.29f, 0.29f, 0.286f), listOf("Datum", "Wat heb je geleerd?", "Wat behoud je?", "Wat ga je anders doen?"),
            listOf(listOf(reflection?.date, reflection?.whatLearned, reflection?.whatRetained, reflection?.whatChange).map { it.orEmpty() }) + List(2) { List(4) { "" } },
            theme, 14f,
        )
    }
}
