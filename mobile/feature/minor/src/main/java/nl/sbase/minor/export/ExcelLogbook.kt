package nl.sbase.minor.export

import java.io.OutputStream
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.floor
import nl.sbase.minor.LearningOutcome
import nl.sbase.minor.SPRINT_NUMBERS
import nl.sbase.minor.SprintFull

// The same sheets, cells, formulas and looks as frontend/src/app/minor/excel/.

internal const val EXCEL_STORIES = 5
internal const val EXCEL_FEEDBACK = 3
private const val BLOCK = 28
private const val LINE_PT = 12.75
private const val MAX_ROW_PT = 409.0
private const val DEFAULT_ROW_PT = 15.0
private const val PAGE_PT = (11.69 - 0.8) * 72 * 0.95
private val MIN_ROW_PT = mapOf(5 to 43.0, 6 to 43.0, 7 to 43.0, 8 to 43.0, 9 to 44.0, 19 to 29.0)
private val LOGBOOK_WIDTHS = listOf(9.453125, 50.6328125, 50.6328125, 50.6328125)

private const val CARMINE = "C00000"
private val calibri = CellFont("Calibri", 11)
private val calibriBold = calibri.copy(bold = true)
private val calibriWhite = calibriBold.copy(color = "FFFFFF")
private val arial = CellFont("Arial", 10)
private val arialBold = arial.copy(bold = true)
private val arialSection = CellFont("Arial", 11, "1A1A1A", bold = true)

private class Tint(val banner: String, val section: String, val cell: String, val head: String)

private val ODD = Tint("E6302B", "FACAC9", "FDF0F0", "FDF0F0")
private val EVEN = Tint("00A1E1", "B0DEF0", "EDF7FD", "B0DEF0")

internal fun writeExcelLogbook(sprints: List<SprintFull>, portfolioUrl: String?, out: OutputStream) =
    WorkbookWriter(excelSheets(sprints, portfolioUrl), "S-Base Minor Module", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()).write(out)

internal fun excelSheets(sprints: List<SprintFull>, portfolioUrl: String?): List<Sheet> = listOf(dashboard(sprints, portfolioUrl), logbook(sprints), lists())

private fun dashboard(sprints: List<SprintFull>, portfolioUrl: String?): Sheet {
    val sheet = Sheet("Dashboard", listOf(14.453125, 6.453125, 9.453125) + List(8) { 9.1796875 })
    val levels = levelGrid(sprints)
    fun style(font: CellFont, fill: String? = null, left: Boolean = false) = CellStyle(font, fill, true, if (left) "left" else "center", "center")
    for (row in 1..7) sheet.heights[row] = 14.25

    sheet.text(1, 1, "LU", style(calibriWhite, CARMINE, left = true))
    sheet.text(1, 2, "Doel", style(calibriWhite, CARMINE))
    sheet.text(1, 3, "Behaald", style(calibriWhite, CARMINE))
    for (number in SPRINT_NUMBERS) {
        sheet.text(1, number + 3, "Sprint $number", style(calibriBold.copy(color = "00E3A4", underline = true), CARMINE)).link = "#'Logboek'!A${(number - 1) * BLOCK + 1}"
    }
    LearningOutcome.entries.forEachIndexed { index, outcome ->
        val row = index + 2
        sheet.text(row, 1, outcome.label, style(calibriBold, left = true))
        sheet.cell(row, 2, CellValue.Number(outcome.target), style(calibriBold))
        sheet.cell(row, 3, CellValue.Formula("COUNTIF(D$row:K$row, \"V\")", SPRINT_NUMBERS.count { levels[it]!![outcome.number] == "V" }), style(calibriBold))
        for (number in SPRINT_NUMBERS) {
            sheet.cell(row, number + 3, CellValue.Formula("Logboek!C${(number - 1) * BLOCK + 18 + index}", levels[number]!!.getValue(outcome.number)), style(calibri))
        }
    }
    val perSprint = SPRINT_NUMBERS.associateWith { number -> levels[number]!!.values.count { it == "V" } }
    sheet.text(7, 1, "Totaal", style(calibriBold, left = true))
    sheet.cell(7, 2, CellValue.Formula("SUM(B2:B6)", LearningOutcome.entries.sumOf { it.target }), style(calibriBold))
    sheet.cell(7, 3, CellValue.Formula("SUM(D6:K7)", perSprint.values.sum()), style(calibriBold))
    for (number in SPRINT_NUMBERS) {
        val column = columnName(number + 3)
        sheet.cell(7, number + 3, CellValue.Formula("COUNTIF(${column}2:${column}6, \"V\")", perSprint.getValue(number)), style(calibri))
    }
    sheet.text(9, 1, "Portfolio ", style(calibriWhite, CARMINE, left = true))
    val portfolio = style(if (portfolioUrl.isNullOrEmpty()) calibri.copy(italic = true, color = "808080") else calibri)
    sheet.text(9, 2, portfolioUrl?.ifEmpty { null } ?: NO_PORTFOLIO, portfolio)
    for (column in 3..11) sheet.cell(9, column, null, portfolio)
    sheet.merges += "B9:K9"
    return sheet
}

private fun logbook(sprints: List<SprintFull>): Sheet {
    val sheet = Sheet("Logboek", LOGBOOK_WIDTHS)
    for (number in SPRINT_NUMBERS) sprintBlock(sheet, number, sprintWithNumber(sprints, number))

    var tallest = 0.0
    for (number in SPRINT_NUMBERS) {
        var block = 0.0
        for (at in 1..BLOCK) {
            val row = (number - 1) * BLOCK + at
            val lines = (2..4).maxOf { column ->
                val cell = sheet.cells[row]?.get(column)
                val text = (cell?.value as? CellValue.Text)?.text
                if (text != null && cell.link == null && cell.style.wrap) wrappedLines(text, LOGBOOK_WIDTHS[column - 1]) else 1
            }
            val wrapped = if (lines > 1) minOf(MAX_ROW_PT, lines * LINE_PT + 3) else 0.0
            val needed = maxOf(wrapped, MIN_ROW_PT[at] ?: 0.0)
            if (needed > (sheet.heights[row] ?: 0.0)) sheet.heights[row] = needed
            block += sheet.heights[row] ?: DEFAULT_ROW_PT
        }
        tallest = maxOf(tallest, block)
    }
    sheet.page = PageSetup(floor(PAGE_PT * 100 / maxOf(tallest, 1.0)).toInt().coerceIn(20, 55), (1..7).map { it * BLOCK })
    return sheet
}

internal fun wrappedLines(text: String, width: Double): Int {
    val perLine = maxOf(1, floor(width * 1.2).toInt())
    return text.split("\n").sumOf { maxOf(1, ceil(it.length / perLine.toDouble()).toInt()) }
}

private fun sprintBlock(sheet: Sheet, number: Int, sprint: SprintFull?) {
    val start = (number - 1) * BLOCK
    val tint = if (number % 2 == 0) EVEN else ODD
    fun blank(row: Int) = (1..4).forEach { sheet.cell(start + row, it, null, CellStyle(fill = tint.cell)) }

    fun section(row: Int, title: String) {
        sheet.heights[start + row] = 16.0
        val style = CellStyle(arialSection, tint.section, horizontal = "left", vertical = "center")
        sheet.text(start + row, 1, title, style)
        for (column in 2..4) sheet.cell(start + row, column, null, style)
    }

    fun heads(row: Int, titles: List<String>, centered: Set<Int> = emptySet()) = titles.forEachIndexed { index, title ->
        sheet.text(start + row, index + 1, title, CellStyle(arialBold, tint.head, true, if (index in centered) "center" else "left", "center", index > 0))
    }

    fun row(row: Int, texts: List<String>, centered: Set<Int> = emptySet()) = texts.mapIndexed { index, text ->
        sheet.text(start + row, index + 1, text, CellStyle(arial, tint.cell, true, if (index in centered) "center" else "left", "top", index > 0))
    }

    sheet.heights[start + 1] = 18.0
    val banner = CellStyle(CellFont("Arial", 13, "FFFFFF", bold = true), tint.banner, horizontal = "center", vertical = "center")
    sheet.text(start + 1, 1, "SPRINT $number", banner)
    for (column in 2..4) sheet.cell(start + 1, column, null, banner)
    sheet.merges += "A${start + 1}:D${start + 1}"
    blank(2)

    section(3, "1. PLANNING (User Stories) ")
    sheet.text(
        start + 3, 4, "Plannen met je plannings Agent",
        CellStyle(arialSection.copy(color = "00A86B"), tint.section, horizontal = "right", vertical = "center"),
    ).link = PLANNING_AGENT_URL
    heads(4, listOf("Story", "Story Omschrijving", "Acceptatie Criteria", "Kwaliteitscriteria"), setOf(0))
    for (index in 0 until EXCEL_STORIES) {
        val story = sprint?.stories?.getOrNull(index)
        val type = story?.storyTypeCode?.ifEmpty { null } ?: if (index == 0) "US" else ""
        row(5 + index, listOf(type, describe(story), acceptance(story), quality(story)), setOf(0))[0].choices = "Lijsten!\$B\$1:\$B\$4"
    }
    blank(10)

    section(11, "2. FEEDBACK (Ontvangen van anderen)")
    heads(12, listOf("Datum", "Van wie", "Feedback", "Jouw actie"))
    for (index in 0 until EXCEL_FEEDBACK) {
        val item = sprint?.feedback?.getOrNull(index)
        row(13 + index, listOf(item?.date, item?.fromWhom, item?.feedback, item?.action).map { it.orEmpty() })
    }

    section(16, "3. ZELFEVALUATIE (Mastery)")
    heads(17, listOf("LU", "Leeruitkomst", "Niveau", "Argumentatie en bewijs"), setOf(0, 2))
    LearningOutcome.entries.forEachIndexed { index, outcome ->
        row(18 + index, listOf("LU ${outcome.number}", outcome.text, levelOf(sprint, outcome.number), argumentationOf(sprint, outcome.number)), setOf(0, 2))[2]
            .choices = "Lijsten!\$A\$1:\$A\$3"
    }
    blank(23)

    section(24, "4. REFLECTIE")
    heads(25, listOf("Datum", "Wat heb je geleerd?", "Wat behoud je?", "Wat ga je anders doen?"))
    val reflection = sprint?.reflection
    row(26, listOf(reflection?.date, reflection?.whatLearned, reflection?.whatRetained, reflection?.whatChange).map { it.orEmpty() })
    for (index in 27..28) row(index, List(4) { "" })
}

private fun lists() = Sheet("Lijsten", listOf(15.0, 15.0), hidden = true).apply {
    listOf("-", "O", "V").forEachIndexed { index, text -> text(index + 1, 1, text) }
    listOf("US", "LS", "RS", "").forEachIndexed { index, text -> text(index + 1, 2, text) }
}

