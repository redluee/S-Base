package nl.sbase.core.store

import java.io.File
import java.security.MessageDigest

/** The last answer of the server per path, one file each: answers can be larger than a database row may be. */
class DocFiles(private val root: File) {
    data class Stored(val path: String, val modules: Set<String>, val fetchedAt: Long, val text: String)

    private fun sha(text: String) =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(40)

    private fun folder(owner: String) = File(root, sha(owner))
    private fun file(owner: String, path: String) = File(folder(owner), sha(path) + ".json")

    fun read(owner: String, path: String): Stored? = read(file(owner, path))

    private fun read(file: File): Stored? = runCatching {
        if (!file.isFile) return null
        file.bufferedReader().use { reader ->
            val (path, modules, at) = header(reader.readLine()) ?: return null
            Stored(path, modules, at, reader.readText())
        }
    }.getOrNull()

    private fun header(line: String?): Triple<String, Set<String>, Long>? {
        val parts = line?.split('\t')?.takeIf { it.size == 3 } ?: return null
        return Triple(parts[2], parts[1].split(',').toSet(), parts[0].toLongOrNull() ?: return null)
    }

    fun write(owner: String, doc: Stored) {
        val target = file(owner, doc.path)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, "${target.name}.${System.nanoTime()}.part")
        part.bufferedWriter().use {
            it.write("${doc.fetchedAt}\t${doc.modules.joinToString(",")}\t${doc.path}\n")
            it.write(doc.text)
        }
        if (!part.renameTo(target)) part.delete()
    }

    /** What is stored, most recent first, without reading the contents. */
    fun list(owner: String): List<Stored> = folder(owner).listFiles { file -> file.name.endsWith(".json") }.orEmpty()
        .sortedByDescending { it.lastModified() }
        .mapNotNull { file ->
            runCatching { file.bufferedReader().use { header(it.readLine()) } }.getOrNull()
                ?.let { (path, modules, at) -> Stored(path, modules, at, "") }
        }

    fun delete(owner: String, path: String) {
        file(owner, path).delete()
    }

    fun clear(owner: String) {
        folder(owner).deleteRecursively()
    }
}
