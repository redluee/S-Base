package nl.sbase.minor.export

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import nl.sbase.core.app.Core
import nl.sbase.minor.Settings
import nl.sbase.minor.SprintFull
import nl.sbase.minor.pretty
import nl.sbase.minor.sprintJson

internal enum class ExportFormat(val extension: String, val mime: String, val title: String) {
    Pdf("pdf", "application/pdf", "PDF"),
    Excel("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel"),
    Json("json", "application/json", "JSON"),
}

internal fun logbookName(username: String?, lastName: String?) =
    listOfNotNull("Integraal_Sprint_Logboek", username, lastName?.trim()?.ifEmpty { null }).joinToString("_")

internal fun exportFileName(format: ExportFormat, name: String, fallback: String): String = when (format) {
    ExportFormat.Json -> "${name.trim().ifEmpty { "sprints_portfolio_export" }}.json".lowercase().replace(Regex("[^a-z0-9_.-]"), "_")
    else -> name.trim().ifEmpty { fallback }.replace(Regex("\\.(pdf|xlsx)$", RegexOption.IGNORE_CASE), "") + ".${format.extension}"
}

/** Makes the file on the phone; [name] is without extension. */
internal suspend fun export(core: Core, format: ExportFormat, sprints: List<SprintFull>, settings: Settings?, name: String = ""): File = withContext(Dispatchers.IO) {
    val file = core.files.output(exportFileName(format, name, logbookName(core.session.account?.username, settings?.lastName)))
    file.outputStream().buffered().use { out ->
        when (format) {
            ExportFormat.Pdf -> writePdfLogbook(sprints, settings?.portfolioUrl, out)
            ExportFormat.Excel -> writeExcelLogbook(sprints, settings?.portfolioUrl, out)
            ExportFormat.Json -> out.write(pretty(JsonArray(sprints.map(::sprintJson))).toByteArray())
        }
    }
    file
}
