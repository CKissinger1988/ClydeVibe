package dev.clydevibe.ui

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class RemoteFileOrganizationTest {
    private val profile = RemoteSshProfile("example.com", "user", remotePath = "/project")
    private val preview = RemoteReadBrowser.Preview("first\n", false)

    @Test fun reviewedPathsAndStrictTransport() {
        val source = listOf("folder", "old.txt")
        val command = RemoteFileOrganization.command(profile, listOf("folder"), "new.txt", source, preview)
        assertTrue(command.contains("StrictHostKeyChecking=yes"))
        assertFalse(runCatching { RemoteFileOrganization.command(profile, listOf("folder"), ".env", source, preview) }.isSuccess)
        assertFalse(runCatching { RemoteFileOrganization.command(profile, emptyList(), "new.txt", source, preview) }.isSuccess)
        assertFalse(RemoteFileOrganization.confirmed("CV_REMOTE_ORGANIZE_CONFIRMED rename\nnoise", true))
    }

    @Test fun actualHelperProtectsExistingFilesAndStaleContent() {
        assumeTrue(runCatching {
            ProcessBuilder(
                "python3", "-c",
                "import ctypes, os; root=os.open('/', os.O_RDONLY | os.O_DIRECTORY); os.close(root); assert hasattr(ctypes.CDLL(None), 'renameat2') and hasattr(os, 'O_NOFOLLOW') and os.open in os.supports_dir_fd and os.mkdir in os.supports_dir_fd and os.stat in os.supports_dir_fd",
            ).start().waitFor() == 0
        }.getOrDefault(false))
        val root = Files.createTempDirectory("remote-organize").toFile().canonicalFile
        try {
            fun run(action: String, expected: String, old: String, new: String, vararg parents: String): Int {
                val process = ProcessBuilder(listOf("python3", "-I", "-c", RemoteFileOrganization.helper,
                    root.path, action, expected, old, new) + parents).redirectErrorStream(true).start()
                process.inputStream.bufferedReader().readText()
                return process.waitFor()
            }
            assertEquals(0, run("mkdir", "-", "-", "folder"))
            assertNotEquals(0, run("mkdir", "-", "-", "folder"))
            val folder = File(root, "folder")
            val source = File(folder, "old.txt").apply { writeText("first\n") }
            val target = File(folder, "new.txt").apply { writeText("existing") }
            val digest = RemoteTextEdit.digest("first\n")
            assertNotEquals(0, run("rename", digest, source.name, target.name, folder.name))
            assertEquals("existing", target.readText())
            assertTrue(source.exists())
            target.delete()
            assertNotEquals(0, run("rename", RemoteTextEdit.digest("stale"), source.name, target.name, folder.name))
            assertEquals(0, run("rename", digest, source.name, target.name, folder.name))
            assertEquals("first\n", target.readText())
            assertFalse(source.exists())
        } finally { root.deleteRecursively() }
    }
}
