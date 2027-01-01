package nl.sbase.minor.export

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A font, fill and placing of a cell. Colours are RRGGBB. */
internal data class CellStyle(
    val font: CellFont? = null,
    val fill: String? = null,
    val border: Boolean = false,
    val horizontal: String? = null,
    val vertical: String? = null,
    val wrap: Boolean = false,
)

internal data class CellFont(
    val name: String, val size: Int, val color: String = "000000", val bold: Boolean = false, val italic: Boolean = false, val underline: Boolean = false,
)

internal sealed interface CellValue {
    data class Text(val text: String) : CellValue
    data class Number(val number: Int) : CellValue
    /** [result] is what shows until the program has worked the formula out. */
    data class Formula(val formula: String, val result: Any) : CellValue
}

internal class Cell(var value: CellValue?, var style: CellStyle, var link: String? = null, var choices: String? = null)

internal data class PageSetup(val scale: Int, val breaksAfter: List<Int>)

internal class Sheet(val name: String, val widths: List<Double>, val hidden: Boolean = false) {
    val cells = sortedMapOf<Int, java.util.SortedMap<Int, Cell>>()
    val heights = sortedMapOf<Int, Double>()
    val merges = mutableListOf<String>()
    var page: PageSetup? = null

    fun cell(row: Int, column: Int, value: CellValue?, style: CellStyle = CellStyle()) =
        Cell(value, style).also { cells.getOrPut(row) { sortedMapOf() }[column] = it }

    fun text(row: Int, column: Int, text: String, style: CellStyle = CellStyle()) = cell(row, column, CellValue.Text(text), style)
}

internal fun columnName(column: Int) = ('A' + column - 1).toString()

private fun escape(text: String) = buildString {
    for (char in text) when {
        char == '&' -> append("&amp;")
        char == '<' -> append("&lt;")
        char == '>' -> append("&gt;")
        char == '"' -> append("&quot;")
        char < ' ' && char != '\n' && char != '\t' && char != '\r' -> Unit
        else -> append(char)
    }
}

/** Writes sheets as an .xlsx file: a zip with one XML file per part. */
internal class WorkbookWriter(private val sheets: List<Sheet>, private val creator: String, private val createdAt: String) {
    private val styles = linkedSetOf(CellStyle())

    fun write(out: OutputStream) {
        val parts = sheets.map(::sheet)
        ZipOutputStream(out).use { zip ->
            fun part(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write((HEAD + content).toByteArray())
                zip.closeEntry()
            }
            part("[Content_Types].xml", contentTypes())
            part("_rels/.rels", ROOT_RELS)
            part("docProps/core.xml", core())
            part("xl/workbook.xml", workbook())
            part("xl/_rels/workbook.xml.rels", workbookRels())
            part("xl/styles.xml", stylesheet())
            parts.forEachIndexed { index, (xml, links) ->
                part("xl/worksheets/sheet${index + 1}.xml", xml)
                if (links.isNotEmpty()) part("xl/worksheets/_rels/sheet${index + 1}.xml.rels", relations(links.mapIndexed { at, url ->
                    "<Relationship Id=\"rId${at + 1}\" Type=\"$DOC/hyperlink\" Target=\"${escape(url)}\" TargetMode=\"External\"/>"
                }))
            }
        }
    }

    private fun sheet(sheet: Sheet): Pair<String, List<String>> {
        val external = mutableListOf<String>()
        val links = StringBuilder()
        val choices = StringBuilder()
        var choiceCount = 0
        val rows = buildString {
            for (row in (sheet.cells.keys + sheet.heights.keys).sorted()) {
                append("<row r=\"$row\"")
                sheet.heights[row]?.let { append(" ht=\"$it\" customHeight=\"1\"") }
                append(">")
                for ((column, cell) in sheet.cells[row].orEmpty()) {
                    val place = "${columnName(column)}$row"
                    append(cell(place, cell))
                    cell.link?.let { link ->
                        if (link.startsWith("#")) links.append("<hyperlink ref=\"$place\" location=\"${escape(link.drop(1))}\"/>") else {
                            external += link
                            links.append("<hyperlink ref=\"$place\" r:id=\"rId${external.size}\"/>")
                        }
                    }
                    cell.choices?.let {
                        choiceCount++
                        choices.append("<dataValidation type=\"list\" allowBlank=\"1\" sqref=\"$place\"><formula1>${escape(it)}</formula1></dataValidation>")
                    }
                }
                append("</row>")
            }
        }
        val xml = buildString {
            append("<worksheet xmlns=\"$MAIN\" xmlns:r=\"$DOC\"><sheetViews><sheetView workbookViewId=\"0\"${if (sheet === sheets.first()) " tabSelected=\"1\"" else ""}/></sheetViews>")
            append("<sheetFormatPr defaultRowHeight=\"15\"/><cols>")
            sheet.widths.forEachIndexed { index, width -> append("<col min=\"${index + 1}\" max=\"${index + 1}\" width=\"$width\" customWidth=\"1\"/>") }
            append("</cols><sheetData>$rows</sheetData>")
            if (sheet.merges.isNotEmpty()) append(sheet.merges.joinToString("", "<mergeCells count=\"${sheet.merges.size}\">", "</mergeCells>") { "<mergeCell ref=\"$it\"/>" })
            if (choiceCount > 0) append("<dataValidations count=\"$choiceCount\">$choices</dataValidations>")
            if (links.isNotEmpty()) append("<hyperlinks>$links</hyperlinks>")
            sheet.page?.let { page ->
                append("<pageMargins left=\"0.4\" right=\"0.4\" top=\"0.4\" bottom=\"0.4\" header=\"0.2\" footer=\"0.2\"/>")
                append("<pageSetup paperSize=\"9\" scale=\"${page.scale}\" orientation=\"portrait\"/>")
                append(page.breaksAfter.joinToString("", "<rowBreaks count=\"${page.breaksAfter.size}\" manualBreakCount=\"${page.breaksAfter.size}\">", "</rowBreaks>") {
                    "<brk id=\"$it\" max=\"16383\" man=\"1\"/>"
                })
            }
            append("</worksheet>")
        }
        return xml to external
    }

    private fun cell(place: String, cell: Cell): String {
        styles += cell.style
        val open = "<c r=\"$place\" s=\"${styles.indexOf(cell.style)}\""
        return when (val value = cell.value) {
            null -> "$open/>"
            is CellValue.Number -> "$open><v>${value.number}</v></c>"
            is CellValue.Text -> if (value.text.isEmpty()) "$open/>" else "$open t=\"inlineStr\"><is><t xml:space=\"preserve\">${escape(value.text)}</t></is></c>"
            is CellValue.Formula -> "$open${if (value.result is String) " t=\"str\"" else ""}><f>${escape(value.formula)}</f><v>${escape(value.result.toString())}</v></c>"
        }
    }

    private fun stylesheet(): String {
        val fonts = (listOf(CellFont("Calibri", 11)) + styles.mapNotNull { it.font }).distinct()
        val fills = styles.mapNotNull { it.fill }.distinct()
        return buildString {
            append("<styleSheet xmlns=\"$MAIN\"><fonts count=\"${fonts.size}\">")
            for (font in fonts) {
                append("<font>")
                if (font.bold) append("<b/>")
                if (font.italic) append("<i/>")
                if (font.underline) append("<u/>")
                append("<sz val=\"${font.size}\"/><color rgb=\"FF${font.color}\"/><name val=\"${font.name}\"/><family val=\"2\"/></font>")
            }
            append("</fonts><fills count=\"${fills.size + 2}\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>")
            for (fill in fills) append("<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF$fill\"/><bgColor indexed=\"64\"/></patternFill></fill>")
            append("</fills><borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border><border>")
            for (side in listOf("left", "right", "top", "bottom")) append("<$side style=\"thin\"><color rgb=\"FFD3D3D3\"/></$side>")
            append("<diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>")
            append("<cellXfs count=\"${styles.size}\">")
            for (style in styles) {
                val font = style.font?.let(fonts::indexOf) ?: 0
                val fill = style.fill?.let { fills.indexOf(it) + 2 } ?: 0
                append("<xf numFmtId=\"0\" fontId=\"$font\" fillId=\"$fill\" borderId=\"${if (style.border) 1 else 0}\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\">")
                append("<alignment")
                style.horizontal?.let { append(" horizontal=\"$it\"") }
                style.vertical?.let { append(" vertical=\"$it\"") }
                if (style.wrap) append(" wrapText=\"1\"")
                append("/></xf>")
            }
            append("</cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")
        }
    }

    private fun contentTypes() = buildString {
        append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"$SHEET_TYPE.sheet.main+xml\"/>")
        append("<Override PartName=\"/xl/styles.xml\" ContentType=\"$SHEET_TYPE.styles+xml\"/>")
        append("<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>")
        for (index in sheets.indices) append("<Override PartName=\"/xl/worksheets/sheet${index + 1}.xml\" ContentType=\"$SHEET_TYPE.worksheet+xml\"/>")
        append("</Types>")
    }

    private fun workbook() = buildString {
        append("<workbook xmlns=\"$MAIN\" xmlns:r=\"$DOC\"><sheets>")
        sheets.forEachIndexed { index, sheet ->
            append("<sheet name=\"${escape(sheet.name)}\" sheetId=\"${index + 1}\"${if (sheet.hidden) " state=\"hidden\"" else ""} r:id=\"rId${index + 1}\"/>")
        }
        append("</sheets><calcPr calcId=\"171027\" fullCalcOnLoad=\"1\"/></workbook>")
    }

    private fun workbookRels() = relations(
        sheets.indices.map { "<Relationship Id=\"rId${it + 1}\" Type=\"$DOC/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } +
            "<Relationship Id=\"rId${sheets.size + 1}\" Type=\"$DOC/styles\" Target=\"styles.xml\"/>",
    )

    private fun relations(items: List<String>) = items.joinToString("", "<Relationships xmlns=\"$PACKAGE/relationships\">", "</Relationships>")

    private fun core() = "<cp:coreProperties xmlns:cp=\"$PACKAGE/metadata/core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
        "xmlns:dcterms=\"http://purl.org/dc/terms/\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"><dc:creator>${escape(creator)}</dc:creator>" +
        "<dcterms:created xsi:type=\"dcterms:W3CDTF\">$createdAt</dcterms:created></cp:coreProperties>"

    private companion object {
        const val HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
        const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        const val DOC = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        const val PACKAGE = "http://schemas.openxmlformats.org/package/2006"
        const val SHEET_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"
        const val ROOT_RELS = "<Relationships xmlns=\"$PACKAGE/relationships\"><Relationship Id=\"rId1\" Type=\"$DOC/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"$PACKAGE/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/></Relationships>"
    }
}
