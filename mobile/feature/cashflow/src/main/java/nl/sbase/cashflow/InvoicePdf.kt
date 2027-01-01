package nl.sbase.cashflow

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import nl.sbase.core.text.t

private const val PAGE_WIDTH = 595.28f
private const val PAGE_HEIGHT = 841.89f
private const val SIDE = 51f
private const val TOP = 56.7f
private const val FOOTER_BOTTOM = 34f
private const val BOTTOM = PAGE_HEIGHT - FOOTER_BOTTOM - 46f
private const val WIDTH = PAGE_WIDTH - 2 * SIDE
private const val GAP = 20f
private const val PAD = 6f
private val ACCENT = Color.parseColor("#008767")
private val TEXT = Color.parseColor("#2b2b2b")
private val TITLE = Color.parseColor("#111111")
private val LIGHT = Color.parseColor("#888888")
private val NOTE = Color.parseColor("#666666")
private val LABEL = Color.parseColor("#555555")
private val RULE = Color.parseColor("#eeeeee")

/** From this length a description may be spread over two pages; any other line stays in one piece. */
private const val LONG_DESCRIPTION = 600

private class Style(
    val size: Float,
    val color: Int = TEXT,
    val bold: Boolean = false,
    val height: Float = 1.16f,
    val spacing: Float = 0f,
    val right: Boolean = false,
)

private val CELL = Style(11f)
private val NUMBER = Style(11f, right = true)
private val COLUMN = Style(10f, LIGHT, bold = true, spacing = 0.5f)

/** Text in a box of a fixed width, with the same line height on every line. */
private class TextBox(private val text: String, private val look: Style, width: Float) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        textSize = look.size
        color = look.color
        typeface = Typeface.create("sans-serif", if (look.bold) Typeface.BOLD else Typeface.NORMAL)
        letterSpacing = look.spacing / look.size
        isLinearText = true
    }
    private val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxOf(width, 1f).toInt())
        .setAlignment(if (look.right) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
        .setIncludePad(false)
        .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        .build()
    val lineHeight = look.size * look.height
    val lines get() = layout.lineCount
    val height = layout.lineCount * lineHeight

    fun draw(canvas: Canvas, x: Float, y: Float, from: Int = 0, until: Int = lines) {
        // The letters stand in the middle of their line, as in the PDF of the website.
        val metrics = paint.fontMetrics
        val drop = (lineHeight - (metrics.descent - metrics.ascent)) / 2 - metrics.ascent
        for (line in from until until) {
            val part = text.substring(layout.getLineStart(line), layout.getLineVisibleEnd(line))
            canvas.drawText(part, x + layout.getLineLeft(line), y + (line - from) * lineHeight + drop, paint)
        }
    }

    val width get() = (0 until lines).maxOfOrNull(layout::getLineWidth) ?: 0f
}

/** A part of the page that is never cut in two. */
private class Block(val height: Float, val draw: Canvas.(y: Float) -> Unit)

private fun stacked(blocks: List<Block>) = Block(blocks.fold(0f) { sum, block -> sum + block.height }) { top ->
    var y = top
    for (block in blocks) {
        block.draw(this, y)
        y += block.height
    }
}

private fun space(height: Float) = Block(height) {}

private fun Canvas.rule(x: Float, y: Float, width: Float, height: Float, color: Int) =
    drawRect(x, y, x + width, y + height, Paint().apply { this.color = color })

/**
 * The invoice as it is sent: the same page as `cashflow-pdf-builder.tsx` makes in the browser. However many lines there are,
 * the column titles come back on every page, a line is never cut in two, and the total stands on the same page as the last
 * line, the dates and the note about the KOR.
 */
class InvoicePdf(private val invoice: Invoice) {
    private val vat = vatGroups(invoice.lines.map { TaxedLine(it.type, it.totalCost, it.vatRate) })
    private val descriptionWidth = WIDTH - 2 * PAD - 55 - 90 - 80 - (if (vat.isEmpty()) 0 else 40)
    private val pages: List<List<Pair<Float, Block>>> = paginate()

    val pageCount get() = pages.size

    private fun paginate(): List<List<Pair<Float, Block>>> {
        val done = mutableListOf<MutableList<Pair<Float, Block>>>(mutableListOf())
        var y = TOP
        fun place(block: Block) {
            done.last() += y to block
            y += block.height
        }
        val titles = columnTitles()
        for (block in listOf(header(), parties(), titles)) place(block)
        for (block in tableBlocks()) {
            val isFull = y + block.height > BOTTOM && y > TOP + titles.height + 1
            if (isFull) {
                done += mutableListOf<Pair<Float, Block>>()
                y = TOP
                place(titles)
            }
            place(block)
        }
        return done
    }

    fun draw(canvas: Canvas, page: Int) {
        canvas.drawColor(Color.WHITE)
        for ((y, block) in pages[page]) block.draw(canvas, y)
        footer(canvas, page + 1)
    }

    fun write(target: File) {
        val document = PdfDocument()
        try {
            for (index in pages.indices) {
                val size = PdfDocument.PageInfo.Builder(Math.round(PAGE_WIDTH), Math.round(PAGE_HEIGHT), index + 1).create()
                val page = document.startPage(size)
                draw(page.canvas, index)
                document.finishPage(page)
            }
            target.parentFile?.mkdirs()
            target.outputStream().use(document::writeTo)
        } finally {
            document.close()
        }
    }

    private fun header(): Block {
        val reference = TextBox(t("Factuurnummer") + " ", Style(11f, Color.parseColor("#444444")), WIDTH / 2)
        val number = TextBox(invoice.invoiceNumber, Style(11f, ACCENT, bold = true), WIDTH / 2)
        val title = TextBox(t("cashflow.pdf.title").uppercase(), Style(14f, TITLE, bold = true, spacing = 1f), WIDTH / 2)
        val space = reference.width + TextBox(" .", Style(11f), 100f).width - TextBox(".", Style(11f), 100f).width
        val right = maxOf(space + number.width, title.width)
        val senderWidth = WIDTH - right - GAP
        val name = invoice.tradeNameDisplay?.ifEmpty { null }?.let { TextBox(it, Style(24f, TITLE, bold = true, spacing = 0.5f), senderWidth) }
        val address = invoice.tradeNameAddress?.ifEmpty { null }?.let { TextBox(it, Style(10f, NOTE, height = 1.4f), senderWidth) }
        val content = maxOf((name?.let { it.height + 4 } ?: 0f) + (address?.height ?: 0f), title.height + 6 + number.height)
        return Block(content + 16 + 2 + 30) { y ->
            name?.draw(this, SIDE, y)
            address?.draw(this, SIDE, y + (name?.let { it.height + 4 } ?: 0f))
            title.draw(this, SIDE + WIDTH - title.width, y)
            val line = y + title.height + 6
            reference.draw(this, SIDE + WIDTH - number.width - space, line)
            number.draw(this, SIDE + WIDTH - number.width, line)
            rule(SIDE, y + content + 16, WIDTH, 2f, ACCENT)
        }
    }

    private fun labelled(label: String, value: String?) = value?.ifEmpty { null }?.let { "${t(label)}: $it" }

    private fun party(title: String, texts: List<String?>, width: Float): Block {
        val heading = TextBox(t(title).uppercase(), COLUMN, width)
        val boxes = texts.filterNot(String?::isNullOrEmpty).map { TextBox(it!!, Style(11f, height = 1.4f), width) }
        return Block(heading.height + 8 + boxes.fold(0f) { sum, box -> sum + box.height + 2 }) { y ->
            heading.draw(this, 0f, y)
            var at = y + heading.height + 8
            for (box in boxes) {
                box.draw(this, 0f, at)
                at += box.height + 2
            }
        }
    }

    private fun parties(): Block {
        val hasSender = !invoice.tradeNameDisplay.isNullOrEmpty()
        val width = if (hasSender) (WIDTH - GAP) / 2 else WIDTH
        val client = party(
            "cashflow.pdf.billedTo",
            listOf(invoice.clientName, invoice.clientAddress, invoice.clientEmail, labelled("cashflow.pdf.kvk", invoice.clientKvk)),
            width,
        )
        val sender = if (!hasSender) null else party(
            "cashflow.pdf.from",
            listOf(
                invoice.tradeNameDisplay, labelled("cashflow.pdf.kvk", invoice.tradeNameKvk),
                labelled("IBAN", invoice.tradeNameIban), labelled("cashflow.pdf.vat", invoice.tradeNameVat),
            ),
            width,
        )
        return Block(maxOf(client.height, sender?.height ?: 0f) + 30) { y ->
            at(SIDE) { client.draw(this, y) }
            sender?.let { block -> at(SIDE + width + GAP) { block.draw(this, y) } }
        }
    }

    private inline fun Canvas.at(x: Float, draw: Canvas.() -> Unit) {
        save()
        translate(x, 0f)
        draw()
        restore()
    }

    /** The boxes of a row from left to right, each in its column. */
    private fun cells(quantity: String, price: String, rate: String, amount: String, style: Style, amountStyle: Style): List<Pair<Float, TextBox>> {
        var x = SIDE + WIDTH - PAD
        fun column(text: String, width: Float, of: Style): Pair<Float, TextBox> {
            x -= width
            return x to TextBox(text, of, width)
        }
        return listOfNotNull(
            column(amount, 80f, amountStyle),
            if (vat.isEmpty()) null else column(rate, 40f, style),
            column(price, 90f, style),
            column(quantity, 55f, style),
        )
    }

    private fun columnTitles(): Block {
        val right = Style(10f, LIGHT, bold = true, spacing = 0.5f, right = true)
        val description = TextBox(t("Omschrijving").uppercase(), COLUMN, descriptionWidth - 8)
        val others = cells(
            t("Aantal").uppercase(), t("cashflow.unitPrice").uppercase(), t("cashflow.vat").uppercase(), t("cashflow.amount").uppercase(), right, right,
        )
        val content = description.height
        return Block(8 + content + 8 + 2) { y ->
            description.draw(this, SIDE + PAD, y + 8)
            for ((x, box) in others) box.draw(this, x, y + 8)
            rule(SIDE, y + 8 + content + 8, WIDTH, 2f, ACCENT)
        }
    }

    private fun tableBlocks(): List<Block> {
        val last = invoice.lines.lastOrNull()
        val closing = last?.takeIf { it.taskDescription.length < LONG_DESCRIPTION }
        val rows = (if (closing == null) invoice.lines else invoice.lines.dropLast(1)).flatMap(::row)
        return rows + stacked((closing?.let(::row).orEmpty()) + totals() + facts() + korNote())
    }

    /** One block, or for a very long description one per line of text, so it can go on to the next page. */
    private fun row(line: Line): List<Block> {
        val isDiscount = line.type == LineType.DISCOUNT
        val description = TextBox(lineTitle(line), CELL, descriptionWidth - 8)
        val small = Style(9f, NOTE)
        val notes = listOfNotNull(
            line.date?.let { dateText(it, DateStyle.Long) to small },
            if (line.type == LineType.TRAVEL && line.taskDescription.isNotBlank()) t("Reiskosten") to small else null,
            if (isDiscount) describeLine(line) to Style(9f, ACCENT) else null,
        ).map { (text, style) -> TextBox(text, style, descriptionWidth - 8) }
        val rate = if (isDiscount) "" else line.vatRate?.let { "$it%" } ?: "–"
        val others = cells(
            if (isDiscount) "" else quantityAndUnit(line), if (isDiscount) "" else price(line.unitPrice), rate, euro(line.totalCost),
            NUMBER, Style(11f, bold = true, right = true),
        )
        val besides = others.maxOf<Pair<Float, TextBox>, Float> { it.second.height }
        val notesHeight = notes.fold(0f) { sum, box -> sum + 2 + box.height }
        fun Canvas.drawNotes(top: Float) {
            var at = top
            for (box in notes) {
                box.draw(this, SIDE + PAD, at + 2)
                at += 2 + box.height
            }
        }
        if (line.taskDescription.length < LONG_DESCRIPTION) {
            val content = maxOf(description.height + notesHeight, besides)
            return listOf(
                Block(content + 2 * PAD + 1) { y ->
                    description.draw(this, SIDE + PAD, y + PAD)
                    drawNotes(y + PAD + description.height)
                    for ((x, box) in others) box.draw(this, x, y + PAD)
                    rule(SIDE, y + content + 2 * PAD, WIDTH, 1f, RULE)
                },
            )
        }
        return (0 until description.lines).map { index ->
            val isFirst = index == 0
            val isLast = index == description.lines - 1
            val top = if (isFirst) PAD else 0f
            val end = if (isLast) notesHeight + PAD + 1 else 0f
            Block(top + description.lineHeight + end) { y ->
                description.draw(this, SIDE + PAD, y + top, index, index + 1)
                if (isFirst) for ((x, box) in others) box.draw(this, x, y + top)
                if (isLast) {
                    drawNotes(y + top + description.lineHeight)
                    rule(SIDE, y + top + description.lineHeight + notesHeight + PAD, WIDTH, 1f, RULE)
                }
            }
        }
    }

    private fun totals(): List<Block> {
        val left = SIDE + WIDTH - 260
        val inner = 260 - 2 * PAD
        fun row(label: String, amount: Double): Block {
            val value = TextBox(euro(amount), NUMBER, inner)
            val name = TextBox(label, Style(11f, LABEL), inner - value.width - 4)
            return Block(maxOf(name.height, value.height) + 2 * PAD) { y ->
                name.draw(this, left + PAD, y + PAD)
                value.draw(this, left + PAD, y + PAD)
            }
        }
        val discounts = invoice.lines.filter { it.type == LineType.DISCOUNT }
        val discount = sumAmounts(discounts.map { it.totalCost })
        val label = when {
            invoice.status == Status.PAID -> "cashflow.pdf.totalPaid"
            invoice.total < 0 -> "cashflow.pdf.totalRefund"
            else -> "cashflow.pdf.totalDue"
        }
        val total = TextBox(euro(invoice.total), Style(13f, ACCENT, bold = true, right = true), inner)
        val name = TextBox(t(label), Style(13f, TITLE, bold = true), inner - total.width - 4)
        val grand = Block(2 + 10 + maxOf(total.height, name.height) + PAD) { y ->
            rule(left, y, 260f, 2f, ACCENT)
            name.draw(this, left + PAD, y + 12)
            total.draw(this, left + PAD, y + 12)
        }
        return buildList {
            add(space(8f))
            if (discounts.isNotEmpty()) {
                add(row(t("cashflow.pdf.subtotal"), sumAmounts(invoice.net, -discount)))
                add(row(t("Korting"), discount))
            }
            if (vat.isNotEmpty()) add(row(t("cashflow.pdf.netTotal"), invoice.net))
            for (group in vat) add(row(t("cashflow.vatOver", "vat" to vatName(group.rate), "amount" to euro(group.net)), group.vat))
            add(grand)
            add(space(12f))
        }
    }

    /** The dates that are on it, and what they are called. */
    internal fun factsOf(): List<Pair<String, String>> {
        val period = invoice.period()
        val isPaid = invoice.status == Status.PAID && invoice.datePaid != null
        val days = period?.let {
            val start = dateText(it.start, DateStyle.Long)
            if (it.start == it.end) start else "$start t/m ${dateText(it.end, DateStyle.Long)}"
        }
        return listOfNotNull(
            invoice.dateCreated?.let { "Factuurdatum" to dateText(it, DateStyle.Long) },
            days?.let { (if (period.start == period.end) "Datum van dienstverlening" else "Periode van dienstverlening") to it },
            if (isPaid) "cashflow.pdf.paidOn" to dateText(invoice.datePaid, DateStyle.Long) else null,
            if (!isPaid && invoice.total > 0 && invoice.paymentDueDate != null)
                "cashflow.dueDate" to dateText(invoice.paymentDueDate, DateStyle.Long) else null,
        ).map { (label, value) -> t(label) to value }
    }

    private fun facts(): List<Block> = factsOf().map { (label, value) ->
        val name = TextBox(label, Style(11f, LIGHT), WIDTH * 0.45f)
        val box = TextBox(value, Style(11f, bold = true, right = true), WIDTH * 0.55f)
        val content = maxOf(name.height, box.height)
        Block(content + 2 * PAD + 1) { y ->
            name.draw(this, SIDE, y + PAD)
            box.draw(this, SIDE + WIDTH * 0.45f, y + PAD)
            rule(SIDE, y + content + 2 * PAD, WIDTH, 1f, RULE)
        }
    } + space(8f)

    private fun korNote(): List<Block> {
        if (!invoice.isKor) return emptyList()
        val text = TextBox(t("cashflow.pdf.korNote"), Style(10f, LABEL, height = 1.5f), WIDTH - 3 - 32)
        return listOf(
            Block(text.height + 24) { y ->
                rule(SIDE, y, WIDTH, text.height + 24, Color.parseColor("#f7f7f5"))
                rule(SIDE, y, 3f, text.height + 24, ACCENT)
                text.draw(this, SIDE + 3 + 16, y + 12)
            },
        )
    }

    private fun footer(canvas: Canvas, page: Int) {
        val style = Style(9f, Color.parseColor("#767676"))
        val thanks = TextBox(t("cashflow.pdf.thanks"), style, WIDTH)
        val count = TextBox(
            t("cashflow.pdf.pageOf", "number" to invoice.invoiceNumber, "page" to page, "pages" to pages.size),
            Style(9f, style.color, right = true), WIDTH,
        )
        val y = PAGE_HEIGHT - FOOTER_BOTTOM - thanks.height
        canvas.rule(SIDE, y - 15, WIDTH, 1f, Color.parseColor("#dddddd"))
        thanks.draw(canvas, SIDE, y)
        count.draw(canvas, SIDE, y)
    }
}
