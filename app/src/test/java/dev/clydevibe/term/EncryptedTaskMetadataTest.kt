package dev.clydevibe.term

import org.junit.Assert.*
import org.junit.Test

class EncryptedTaskMetadataTest {
    @Test fun roundTripAndAuthentication() {
        val entry = TaskInbox.create("Build project", TaskInbox.Priority.NORMAL, 100L)!!
        val rows = PortableTaskMetadata.select(listOf(entry), setOf(entry.id), false)!!
        val payload = PortableTaskMetadata.encode(rows)
        val password = "an adequate passphrase".toCharArray()
        val encrypted = EncryptedTaskMetadata.seal(payload, password)!!
        assertFalse(encrypted.contains("Build project"))
        assertEquals(rows, EncryptedTaskMetadata.open(encrypted, password))
        assertNull(EncryptedTaskMetadata.open(encrypted, "other valid passphrase".toCharArray()))
        val index = encrypted.length - 4
        val changed = encrypted.replaceRange(index, index + 1, if (encrypted[index] == 'A') "B" else "A")
        assertNull(EncryptedTaskMetadata.open(changed, password))
        assertEquals(encrypted, EncryptedTaskMetadata.readEnvelope(encrypted.byteInputStream()))
        assertNull(EncryptedTaskMetadata.readEnvelope("x".repeat(EncryptedTaskMetadata.MAX_ENVELOPE + 1).byteInputStream()))
    }
}
