package nl.sbase.resume.pdf

import java.util.Locale

/**
 * Android can draw a PDF but not put links or a title in it. This adds both as an update at the end of the file,
 * which is how PDF is meant to be changed. Gives the file as it was when its structure is not as expected.
 */
object PdfPatch {
    fun apply(pdf: ByteArray, links: List<List<Mark.Link>>, pageHeight: Int, title: String, author: String): ByteArray =
        runCatching { patched(pdf, links, pageHeight, title, author) }.getOrDefault(pdf)

    private fun patched(pdf: ByteArray, links: List<List<Mark.Link>>, pageHeight: Int, title: String, author: String): ByteArray {
        val text = String(pdf, Charsets.ISO_8859_1)
        val start = Regex("startxref\\s+(\\d+)").findAll(text).last().groupValues[1].toInt()
        val offsets = offsets(text, start)
        val trailer = text.substring(text.indexOf("trailer", start))
        val root = reference(trailer, "Root")
        val size = Regex("/Size\\s+(\\d+)").find(trailer)!!.groupValues[1].toInt()
        fun body(id: Int): String {
            val from = text.indexOf("obj", offsets.getValue(id)) + 3
            return text.substring(from, text.indexOf("endobj", from)).trim()
        }
        fun pages(id: Int): List<Int> {
            val node = body(id)
            val kids = Regex("/Kids\\s*\\[([^]]*)]").find(node) ?: return listOf(id)
            return Regex("(\\d+)\\s+\\d+\\s+R").findAll(kids.groupValues[1]).flatMap { pages(it.groupValues[1].toInt()) }.toList()
        }

        val out = StringBuilder("\n")
        val places = sortedMapOf<Int, Int>()
        fun write(id: Int, content: String) {
            places[id] = pdf.size + out.length
            out.append("$id 0 obj\n$content\nendobj\n")
        }
        pages(reference(body(root), "Pages")).forEachIndexed { index, id ->
            val page = body(id)
            val own = links.getOrNull(index).orEmpty()
            if (own.isEmpty() || "/Annots" in page) return@forEachIndexed
            write(id, page.dropLast(2) + "/Annots [" + own.joinToString("\n") { annotation(it, pageHeight) } + "]\n>>")
        }
        write(size, "<</Title ${hex(title)}${if (author.isBlank()) "" else " /Author ${hex(author)}"} /Producer (S-Base)>>")
        val table = pdf.size + out.length
        out.append("xref\n")
        for ((id, place) in places) out.append("$id 1\n${String.format(Locale.ROOT, "%010d", place)} 00000 n \n")
        out.append("trailer\n<</Size ${size + 1} /Root $root 0 R /Info $size 0 R /Prev $start>>\nstartxref\n$table\n%%EOF\n")
        return pdf + out.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private fun offsets(text: String, start: Int): Map<Int, Int> = buildMap {
        val lines = text.substring(start, text.indexOf("trailer", start)).lines().map { it.trim() }.filter { it.isNotEmpty() }
        check(lines.first() == "xref")
        var next = 0
        for (line in lines.drop(1)) {
            val parts = line.split(' ')
            if (parts.size == 2) next = parts[0].toInt() else put(next++, parts[0].toInt())
        }
    }

    private fun reference(dictionary: String, name: String) = Regex("/$name\\s+(\\d+)\\s+\\d+\\s+R").find(dictionary)!!.groupValues[1].toInt()

    private fun annotation(link: Mark.Link, pageHeight: Int): String {
        val box = link.box
        val corners = listOf(box.left, pageHeight - box.bottom, box.right, pageHeight - box.top)
            .joinToString(" ") { String.format(Locale.ROOT, "%.2f", it) }
        return "<</Type /Annot /Subtype /Link /Rect [$corners] /Border [0 0 0] /A <</S /URI /URI (${address(link.url)})>>>>"
    }

    /** Only ASCII, without what has a meaning in a PDF text. */
    private fun address(url: String) = buildString {
        for (byte in url.toByteArray()) {
            val code = byte.toInt() and 0xFF
            if (code in 0x21..0x7E && code.toChar() !in "()\\<>") append(code.toChar()) else append("%%%02X".format(Locale.ROOT, code))
        }
    }

    private fun hex(text: String) = "<FEFF" + text.toByteArray(Charsets.UTF_16BE).joinToString("") { "%02X".format(Locale.ROOT, it) } + ">"
}
