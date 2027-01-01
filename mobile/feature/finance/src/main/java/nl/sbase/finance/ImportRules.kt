package nl.sbase.finance

import androidx.compose.runtime.Immutable
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.JsonArray
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.Omit
import nl.sbase.core.net.body

/** Ported from `frontend/src/app/finance/lib/finance-import.ts`. */
const val FORMAT_CSV = "ing-csv"
const val FORMAT_CAMT = "camt053"

fun importFormat(content: String): String = if (content.removePrefix("\uFEFF").trimStart().startsWith("<")) FORMAT_CAMT else FORMAT_CSV

private fun refuse(key: String): Nothing = throw ApiException(key, 400)

data class Statement(val name: String, val content: String)

/**
 * Reads a statement as text. Banks also hand out a ZIP with one file in it, which is opened here because a phone makes
 * that awkward. The name of a shared file often has no extension, so the content counts as well.
 */
fun readStatement(name: String, mime: String, bytes: ByteArray): Statement {
    if (bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() && bytes[2] == 3.toByte()) return unzipped(bytes)
    if (bytes.size > IMPORT_MAX_BYTES) refuse("finance.import.size")
    val known = Regex("\\.(csv|xml)$", RegexOption.IGNORE_CASE).containsMatchIn(name) || "csv" in mime || "xml" in mime
    if (bytes.any { it == 0.toByte() } || bytes.decodeToString(0, minOf(4, bytes.size)) == "%PDF") refuse("finance.import.fileType")
    val content = decoded(bytes)
    if (!known && importFormat(content) == FORMAT_CSV && !content.lineSequence().first().contains(Regex("[;,]"))) refuse("finance.import.fileType")
    return Statement(name, content)
}

private fun decoded(bytes: ByteArray): String = try {
    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString()
} catch (_: CharacterCodingException) {
    String(bytes, Charset.forName("windows-1252")).also { if (importFormat(it) == FORMAT_CAMT) refuse("finance.import.xml") }
}

private fun unzipped(bytes: ByteArray): Statement {
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        while (true) {
            val entry = runCatching { zip.nextEntry }.getOrNull() ?: refuse("finance.import.fileType")
            if (entry.isDirectory || !Regex(".*\\.(csv|xml)", RegexOption.IGNORE_CASE).matches(entry.name)) continue
            val content = ByteArray(IMPORT_MAX_BYTES + 1)
            var size = 0
            while (size < content.size) {
                val read = zip.read(content, size, content.size - size)
                if (read < 0) break
                size += read
            }
            if (size > IMPORT_MAX_BYTES) refuse("finance.import.size")
            return Statement(entry.name.substringAfterLast('/'), decoded(content.copyOf(size)))
        }
    }
}

/** Where a bank account of the file goes. */
@Immutable
sealed interface Target {
    data object Skip : Target
    data object New : Target
    data class Existing(val id: Long) : Target
}

@Immutable
data class ImportChoice(
    val target: Target,
    val name: String = "",
    val type: String = "current",
    val extendOpening: Boolean = false,
    val dates: Set<String> = emptySet(),
)

enum class RowState { New, Same, Conflict }

@Immutable
data class ImportRow(val date: String, val balanceCents: Long, val expectedCents: Long?) {
    val state get() = if (expectedCents == balanceCents) RowState.Same else if (expectedCents == null) RowState.New else RowState.Conflict
}

fun importRows(source: ImportSource, data: FinanceData, target: Target): List<ImportRow> {
    val id = (target as? Target.Existing)?.id
    val known = if (id == null) emptyMap() else data.observations.filter { it.accountId == id }.associate { it.date to it.balanceCents }
    return source.balances.map { ImportRow(it.date, it.balanceCents, known[it.date]) }
}

fun defaultChoice(source: ImportSource, data: FinanceData, target: Target, name: String): ImportChoice = ImportChoice(
    target, name.take(NAME_MAX), source.suggestedType ?: "current",
    dates = importRows(source, data, target).filter { it.state != RowState.Conflict }.map { it.date }.toSet(),
)

fun initialChoices(sources: List<ImportSource>, data: FinanceData, defaultName: (ImportSource) -> String): Map<String, ImportChoice> =
    sources.associate { source ->
        val target = source.matchedAccountId?.let(Target::Existing) ?: if (data.accounts.isEmpty()) Target.New else Target.Skip
        source.sourceKey to defaultChoice(source, data, target, source.suggestedName ?: defaultName(source))
    }

@Immutable
class ImportReview(
    val selections: JsonArray,
    /** How many day balances will be written. */
    val count: Int,
    val missingConsent: Boolean,
    val duplicates: Boolean,
    val skipped: Int,
    val unnamed: Boolean,
) {
    val isReady get() = count > 0 && !missingConsent && !duplicates && !unnamed
}

fun reviewImport(sources: List<ImportSource>, choices: Map<String, ImportChoice>, data: FinanceData): ImportReview {
    val accounts = data.accounts.associateBy { it.id }
    val targets = ArrayList<Long>()
    var count = 0
    var missingConsent = false
    var unnamed = false
    val selections = sources.mapNotNull { source ->
        val choice = choices[source.sourceKey]?.takeIf { it.target != Target.Skip && it.dates.isNotEmpty() } ?: return@mapNotNull null
        val rows = importRows(source, data, choice.target).filter { it.date in choice.dates }
        val account = (choice.target as? Target.Existing)?.let {
            targets += it.id
            accounts[it.id]
        }
        count += rows.size
        if (account != null && !choice.extendOpening && rows.any { it.date < account.openingDate }) missingConsent = true
        if (choice.target == Target.New && choice.name.isBlank()) unnamed = true
        body(
            "sourceKey" to source.sourceKey,
            "accountId" to ((choice.target as? Target.Existing)?.id ?: Omit),
            "newAccount" to if (choice.target == Target.New) mapOf("name" to choice.name.trim(), "type" to choice.type) else Omit,
            "extendOpening" to choice.extendOpening,
            "entries" to rows.map { mapOf("date" to it.date, "expectedCents" to it.expectedCents) },
        )
    }
    return ImportReview(
        JsonArray(selections), count, missingConsent, targets.size != targets.toSet().size,
        sources.count { it.needsBalance || (choices[it.sourceKey]?.target ?: Target.Skip) == Target.Skip }, unnamed,
    )
}
