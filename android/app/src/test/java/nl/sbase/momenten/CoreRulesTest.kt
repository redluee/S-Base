package nl.sbase.momenten

import nl.sbase.momenten.core.AddressRules
import nl.sbase.momenten.core.Bucket
import nl.sbase.momenten.core.FolderRules
import nl.sbase.momenten.core.MediaKind
import nl.sbase.momenten.core.MediaTypes
import nl.sbase.momenten.core.PairingLink
import nl.sbase.momenten.core.Selection
import nl.sbase.momenten.data.FolderEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreRulesTest {
    @Test
    fun `http only for private and tailscale hosts`() {
        val private = listOf(
            "localhost", "127.0.0.1", "10.0.0.5", "172.16.0.1", "172.31.255.254", "192.168.1.20", "100.64.0.1",
            "100.127.255.254", "server.tail1234.ts.net",
        )
        private.forEach { assertTrue(it, AddressRules.isPrivateHost(it)) }
        val public = listOf(
            "example.com", "8.8.8.8", "172.32.0.1", "100.63.0.1", "100.128.0.1", "192.169.0.1", "10.0.0.5.example.com",
            "ts.net.example.com", "server.local",
        )
        public.forEach { assertFalse(it, AddressRules.isPrivateHost(it)) }
    }

    @Test
    fun `addresses are reduced to an origin with the right scheme`() {
        fun ok(input: String) = (AddressRules.normalize(input) as AddressRules.Result.Ok).origin
        assertEquals("https://sbase.example.com", ok(" sbase.example.com "))
        assertEquals("https://sbase.example.com", ok("https://sbase.example.com/photos?x=1"))
        assertEquals("http://192.168.1.20:3000", ok("192.168.1.20:3000"))
        assertEquals("http://box.tail1.ts.net", ok("http://box.tail1.ts.net/"))
        assertEquals(AddressRules.Result.Insecure, AddressRules.normalize("http://sbase.example.com"))
        listOf("", "ftp://host", "two words", "https://user:pw@example.com").forEach {
            assertEquals(it, AddressRules.Result.Invalid, AddressRules.normalize(it))
        }
    }

    @Test
    fun `pairing links are parsed and others refused`() {
        assertEquals(
            PairingLink("https://sbase.example.com", "ABCD1234"),
            PairingLink.parse("sbasefoto://pair?url=https%3A%2F%2Fsbase.example.com&code=ABCD1234"),
        )
        listOf(
            "https://pair?url=a&code=b",
            "sbasefoto://other?url=a&code=b",
            "sbasefoto://pair?url=a",
            "sbasefoto://pair?code=b",
            "sbasefoto://pair",
            "sbasefoto://pair?url=%zz&code=b",
            "not a link",
        ).forEach { assertNull(it, PairingLink.parse(it)) }
    }

    private fun bucket(id: Long, path: String) = Bucket(id, path.trim('/').substringAfterLast('/'), path, 1, 1, null)

    @Test
    fun `only the camera is on by default and later folders are offered`() {
        val first = FolderRules.discover(
            listOf(bucket(1, "DCIM/Camera/"), bucket(2, "Pictures/Screenshots/"), bucket(3, "Download/")),
            emptyList(),
        )
        assertEquals(listOf(true, false, false), first.map { it.enabled })
        assertTrue(first.none { it.isNew })

        val known = listOf(FolderEntity(1, "Camera", "DCIM/Camera/", true, 0, false))
        val later = FolderRules.discover(listOf(bucket(1, "DCIM/Camera/"), bucket(4, "Pictures/Signal/")), known)
        assertEquals(listOf(4L), later.map { it.bucketId })
        assertFalse(later.single().enabled)
        assertTrue(later.single().isNew)
    }

    @Test
    fun `iphone formats count as photos and videos, also without a mime type`() {
        listOf("image/heic", "image/heif", "image/heic-sequence", "image/heif-sequence").forEach {
            assertEquals(it, MediaKind.IMAGE, MediaTypes.kind(it, "IMG_0001.HEIC"))
        }
        assertEquals(MediaKind.VIDEO, MediaTypes.kind("video/quicktime", "IMG_0001.MOV"))
        listOf(null, "", "application/octet-stream").forEach { mime ->
            assertEquals(MediaKind.IMAGE, MediaTypes.kind(mime, "IMG_0001.HEIC"))
            assertEquals(MediaKind.IMAGE, MediaTypes.kind(mime, "IMG_0001.heif"))
            assertEquals(MediaKind.VIDEO, MediaTypes.kind(mime, "IMG_0001.MOV"))
        }
        assertNull(MediaTypes.kind("application/pdf", "file.pdf"))
    }

    @Test
    fun `names keep their extension and only get one when missing`() {
        assertEquals("IMG_0001.HEIC", MediaTypes.uploadName("IMG_0001.HEIC", "image/heic"))
        assertEquals("IMG_0001.MOV", MediaTypes.uploadName("IMG_0001.MOV", "video/quicktime"))
        assertEquals("photo.jpeg", MediaTypes.uploadName("photo.jpeg", "image/heic"))
        assertEquals("photo.heic", MediaTypes.uploadName("photo", "image/heic"))
        assertEquals("clip.mov", MediaTypes.uploadName("clip", "video/quicktime"))
    }

    @Test
    fun `drag selection grows and shrinks and skips what is already on the server`() {
        val ids = listOf(1L, 2L, 3L, 4L, 5L)
        val free = { id: Long -> id != 3L }
        assertEquals(setOf(1L, 2L, 4L), Selection.drag(ids, emptySet(), 0, 3, true, free))
        assertEquals(setOf(1L, 2L), Selection.drag(ids, emptySet(), 0, 1, true, free))
        assertEquals(setOf(5L), Selection.drag(ids, setOf(1, 2, 5), 0, 3, false, free))
        assertEquals(setOf(1L, 2L), Selection.day(listOf(1, 2, 3), emptySet(), free))
        assertEquals(emptySet<Long>(), Selection.day(listOf(1, 2, 3), setOf(1, 2), free))
    }
}
