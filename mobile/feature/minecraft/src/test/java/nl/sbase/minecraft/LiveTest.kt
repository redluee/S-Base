package nl.sbase.minecraft

import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.LocalFile
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reads from a real backend and makes a template. No server is ever made or started. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveTest {
    private val core by lazy { liveCore() }

    @Test
    fun everything() = runBlocking {
        for (doc in listOf(MinecraftDocs.servers, MinecraftDocs.templates, MinecraftDocs.found)) assertNull(doc.path, core.store.refresh(doc))
        // The list of versions comes from the internet, which a test machine may not reach.
        core.store.refresh(MinecraftDocs.versions)?.let { assertEquals("minecraft.downloadFailed", it.key) }
        assertEquals(404, core.store.refresh(MinecraftDocs.server("bestaat-niet"))?.status)

        val api = MinecraftApi(core)
        val name = "Test " + UUID.randomUUID().toString().take(8)
        val template = api.createTemplate(name, "Uit een test", "fabric", "1.21.1", WIZARD_JAVA_ARGS, wizardResult(wizardStart(), name, withSeed = false))
        try {
            val file = LocalFile(UUID.randomUUID().toString(), "pack.zip", "application/zip")
            ZipOutputStream(File(core.store.uploads, file.token).apply { parentFile?.mkdirs() }.outputStream()).use {
                it.putNextEntry(ZipEntry("pack.mcmeta"))
                it.write("{}".toByteArray())
            }
            api.upload("templates/${template.templateId}", Folder.Datapacks, file)
            val bad = LocalFile(UUID.randomUUID().toString(), "script.sh", "text/plain")
            File(core.store.uploads, bad.token).writeText("x")
            assertEquals(400, (runCatching { api.upload("templates/${template.templateId}", Folder.Mods, bad) }.exceptionOrNull() as? ApiException)?.status)
            assertNull(core.store.refresh(MinecraftDocs.templates))
            val saved = core.store.peek(MinecraftDocs.templates)!!.first { it.templateId == template.templateId }
            assertEquals(name, saved.name)
            assertTrue("difficulty" in saved.propertiesJson.orEmpty())
        } finally {
            api.deleteTemplate(template.templateId)
        }
        assertNull(core.store.refresh(MinecraftDocs.templates))
        assertTrue(core.store.peek(MinecraftDocs.templates)!!.none { it.templateId == template.templateId })
    }
}
