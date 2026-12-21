package app.voxlocal.data.files

import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelPaths
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NoBackupModelFileStoreTest {
    @Test
    fun inspectHashesOnlyTheManagedFileAndDeleteRemovesBothCopies() {
        val root = Files.createTempDirectory("voxlocal-models").toFile()
        val outside = root.parentFile.resolve("voxlocal-outside-${root.name}")
        try {
            val store = NoBackupModelFileStore(root)
            val id = ModelId("sample-asr")
            val managed = root.resolve(ModelPaths.finalRelative(id))
            val partial = root.resolve(ModelPaths.partialRelative(id))
            managed.parentFile.mkdirs()
            partial.parentFile.mkdirs()
            managed.writeBytes("abc".toByteArray())
            partial.writeBytes("partial".toByteArray())
            outside.writeBytes("secret".toByteArray())

            val facts = store.inspect(id, "../${outside.name}")
            assertTrue(facts.exists)
            assertEquals(3L, facts.lengthBytes)
            // NIST SHA-256 short message for the three bytes a, b, and c. This is not a model digest.
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", facts.sha256Hex)
            assertEquals(ModelPaths.finalRelative(id), facts.relativePath)
            assertEquals("secret", outside.readText())

            val ignoredPartial = store.inspect(id, ModelPaths.partialRelative(id))
            assertEquals(facts.sha256Hex, ignoredPartial.sha256Hex)

            val leftover = root.resolve(managedBackupRelative(id))
            leftover.parentFile.mkdirs()
            leftover.writeBytes("previous".toByteArray())

            store.deleteManaged(id)
            assertFalse(managed.exists())
            assertFalse(partial.exists())
            assertFalse(leftover.exists())
            assertEquals("secret", outside.readText())
            assertFalse(store.inspect(id, ModelPaths.finalRelative(id)).exists)
        } finally {
            root.deleteRecursively()
            outside.delete()
        }
    }

    @Test
    fun aModelIdCannotCarryAPath() {
        assertThrows(IllegalArgumentException::class.java) { ModelId("") }
        assertThrows(IllegalArgumentException::class.java) { ModelId(".") }
        assertThrows(IllegalArgumentException::class.java) { ModelId("..") }
        assertThrows(IllegalArgumentException::class.java) { ModelId("a/b") }
        assertThrows(IllegalArgumentException::class.java) { ModelId("a\\b") }
        assertThrows(IllegalArgumentException::class.java) { ModelId("a..b") }
        assertThrows(IllegalArgumentException::class.java) { ModelId("a:b") }
    }
}
