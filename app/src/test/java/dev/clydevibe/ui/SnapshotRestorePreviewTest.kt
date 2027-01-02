package dev.clydevibe.ui

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class SnapshotRestorePreviewTest {
    @Test fun acceptsOnlyFinalDigestMarker() {
        val hash = "a".repeat(64)
        assertEquals(hash, SnapshotRestorePreview.reviewedHash("Entries: 5\nClydevibe-SHA256: $hash\n"))
        assertNull(SnapshotRestorePreview.reviewedHash(hash))
        assertNull(SnapshotRestorePreview.reviewedHash("Clydevibe-SHA256: $hash\nother"))
        assertNull(SnapshotRestorePreview.reviewedHash("Clydevibe-SHA256: invalid"))
    }

    @Test fun commandsShareBoundedValidationAndQuotePaths() {
        val cmd = SnapshotRestorePreview.previewCommand("/root/path with 'quote'.tar.gz")
        assertTrue(cmd.contains("timeout --kill-after=2s 180s"))
        assertTrue(cmd.contains("MAX_ENTRIES = 100000"))
        assertTrue(cmd.contains("MAX_BYTES = 4 * 1024**3"))
        assertTrue(cmd.contains("members[:100]"))
        assertTrue(cmd.contains("os.O_NOFOLLOW"))
        assertTrue(cmd.contains(" preview '/root/path with "))
        val hash = "b".repeat(64)
        val restore = SnapshotRestorePreview.restoreCommand("/root/copy.tar.gz", "/root/restored", hash)
        assertTrue(restore.contains("timeout --kill-after=2s 300s"))
        assertTrue(restore.contains(" restore '/root/copy.tar.gz' '/root/restored' '$hash'"))
        assertTrue(restore.contains("renameat2"))
        assertTrue(restore.contains(".clydevibe-restore-"))
        assertFalse(restore.contains("os.mkdir(target, 0o700)"))
        assertTrue(runCatching { SnapshotRestorePreview.restoreCommand("archive", "target", "invalid") }.isFailure)
    }

    @Test fun newSnapshotRecordsAdvisoryProvenanceBoundToArchiveDigest() {
        val dir = Files.createTempDirectory("snapshot-provenance").toFile()
        try {
            val project = File(dir, "project with spaces").apply { mkdir() }
            File(project, "file.txt").writeText("test")
            val archive = File(dir, "archive.tar.gz")
            fun run(command: String): Pair<Int, String> {
                val p = ProcessBuilder("bash", "-c", command).directory(dir).redirectErrorStream(true).start()
                val output = p.inputStream.bufferedReader().readText()
                return p.waitFor() to output
            }
            assumeTrue(
                run(
                    "python3 -c 'import hashlib, os; assert hasattr(hashlib, \"file_digest\") and hasattr(os, \"link\") and os.link in os.supports_follow_symlinks'",
                ).first == 0,
            )
            val (code, output) = run(SnapshotRestorePreview.createCommand(project.path, archive.path, "Build 'test'"))
            assertEquals(output, 0, code)
            val (previewCode, preview) = run(SnapshotRestorePreview.previewCommand(archive.path))
            assertEquals(preview, 0, previewCode)
            assertTrue(preview.contains("Recorded provenance (advisory"))
            assertTrue(preview.contains("Build"))
            assertNotNull(SnapshotRestorePreview.reviewedHash(preview))
            File(archive.path + ".json").writeText("{}")
            val (legacyCode, legacy) = run(SnapshotRestorePreview.previewCommand(archive.path))
            assertEquals(legacy, 0, legacyCode)
            assertTrue(legacy.contains("provenance unavailable"))
            assertNotNull(SnapshotRestorePreview.reviewedHash(legacy))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun creatorPreservesExistingArchiveAndMetadataAndRejectsLinkedStorage() {
        val dir = Files.createTempDirectory("snapshot-exclusive").toFile()
        try {
            val project = File(dir, "project").apply { mkdir() }
            File(project, "file.txt").writeText("project contents")
            val archive = File(dir, "archive.tar.gz").apply { writeText("existing archive") }
            val metadata = File(dir, "archive.tar.gz.json")
            fun run(path: File): Pair<Int, String> {
                val p = ProcessBuilder("bash", "-c", SnapshotRestorePreview.createCommand(project.path, path.path, "Test"))
                    .directory(dir).redirectErrorStream(true).start()
                return p.inputStream.bufferedReader().readText().let { p.waitFor() to it }
            }
            assertNotEquals(0, run(archive).first)
            assertEquals("existing archive", archive.readText())
            assertFalse(metadata.exists())
            archive.delete()
            metadata.writeText("existing metadata")
            assertNotEquals(0, run(archive).first)
            assertEquals("existing metadata", metadata.readText())
            assertFalse(archive.exists())
            val outside = File(dir, "outside").apply { mkdir() }
            val link = File(dir, "linked")
            Files.createSymbolicLink(link.toPath(), outside.toPath())
            assertNotEquals(0, run(File(link, "nested/archive.tar.gz")).first)
            assertFalse(File(outside, "nested").exists())
            assertNotEquals(0, run(File(project, "archive.tar.gz")).first)
        } finally { dir.deleteRecursively() }
    }

    @Test fun actualArchiveValidationRejectsUnsafeStructureBeforeCreatingDestination() {
        fun run(command: String, dir: File): Pair<Int, String> {
            val p = ProcessBuilder("bash", "-c", command).directory(dir).redirectErrorStream(true).start()
            val output = p.inputStream.bufferedReader().readText()
            return p.waitFor() to output
        }
        val dir = Files.createTempDirectory("snapshot-check").toFile()
        try {
            assumeTrue(run("python3 -c 'import tarfile; assert hasattr(tarfile, \"data_filter\")'", dir).first == 0)
            val generator = File(dir, "make.py")
            generator.writeText("""
import io, tarfile
def archive(name, entries):
    with tarfile.open(name + '.tar.gz', 'w:gz') as tar:
        for path, kind, link in entries:
            member = tarfile.TarInfo(path)
            member.type = kind
            member.linkname = link
            data = b'hello' if kind == tarfile.REGTYPE else b''
            member.size = len(data)
            tar.addfile(member, io.BytesIO(data) if data else None)
f, d, s, h = tarfile.REGTYPE, tarfile.DIRTYPE, tarfile.SYMTYPE, tarfile.LNKTYPE
archive('good', [('.', d, ''), ('./file.txt', f, ''), ('./alias', s, 'file.txt'), ('./hard', h, './file.txt')])
archive('traversal', [('../escape', f, '')])
archive('absolute', [('/escape', f, '')])
archive('link', [('alias', s, '../outside')])
archive('special', [('fifo', tarfile.FIFOTYPE, '')])
archive('duplicate', [('file', f, ''), ('./file', f, '')])
archive('ancestor', [('file', f, ''), ('file/child', f, '')])
archive('chain', [('file', f, ''), ('alias', s, 'file'), ('chain', s, 'alias')])
""".trimIndent())
            assertEquals(0, run("python3 make.py", dir).first)
            val good = File(dir, "good.tar.gz").absolutePath
            val target = File(dir, "restored")
            val (previewCode, listing) = run(SnapshotRestorePreview.previewCommand(good), dir)
            assertEquals(listing, 0, previewCode)
            val digest = SnapshotRestorePreview.reviewedHash(listing)!!
            assertFalse(target.exists())
            assertNotEquals(0, run(SnapshotRestorePreview.restoreCommand(good, target.absolutePath, "0".repeat(64)), dir).first)
            assertFalse(target.exists())
            val (restoreCode, restoreOutput) = run(SnapshotRestorePreview.restoreCommand(good, target.absolutePath, digest), dir)
            assertEquals(restoreOutput, 0, restoreCode)
            assertEquals("hello", File(target, "file.txt").readText())
            assertEquals("hello", File(target, "hard").readText())
            assertTrue(Files.isSymbolicLink(File(target, "alias").toPath()))
            assertTrue(dir.listFiles()?.none { it.name.contains(".clydevibe-restore-") } == true)
            val existing = File(dir, "existing-dest").apply { mkdir() }
            File(existing, "keep.txt").writeText("keep")
            assertNotEquals(0, run(SnapshotRestorePreview.restoreCommand(good, existing.absolutePath, digest), dir).first)
            assertEquals("keep", File(existing, "keep.txt").readText())
            assertFalse(File(existing, "file.txt").exists())
            val realParent = File(dir, "real-parent").apply { mkdir() }
            File(realParent, "nested").mkdir()
            val aliasParent = File(dir, "alias-parent")
            Files.createSymbolicLink(aliasParent.toPath(), realParent.toPath())
            val linkedTarget = File(aliasParent, "nested/restored")
            assertNotEquals(0, run(SnapshotRestorePreview.restoreCommand(good, linkedTarget.absolutePath, digest), dir).first)
            assertFalse(File(realParent, "nested/restored").exists())
            val blockedParent = File(dir, "blocked-parent").apply { mkdir() }
            blockedParent.setWritable(false, false)
            try {
                val blockedTarget = File(blockedParent, "restored")
                assertNotEquals(0, run(SnapshotRestorePreview.restoreCommand(good, blockedTarget.absolutePath, digest), dir).first)
                assertFalse(blockedTarget.exists())
            } finally {
                blockedParent.setWritable(true, false)
            }
            val hook = File(dir, "extract-hook").apply { mkdir() }
            File(hook, "sitecustomize.py").writeText(
                "import tarfile\n" +
                    "def _boom(self, *args, **kwargs):\n" +
                    "    raise RuntimeError('forced extract failure')\n" +
                    "tarfile.TarFile.extractall = _boom\n"
            )
            val interrupted = File(dir, "interrupted-restore")
            val interruptedProcess = ProcessBuilder(
                "bash", "-c", SnapshotRestorePreview.restoreCommand(good, interrupted.absolutePath, digest)
            ).directory(dir).redirectErrorStream(true)
            interruptedProcess.environment()["PYTHONPATH"] = hook.absolutePath
            val interruptedRun = interruptedProcess.start()
            val interruptedOutput = interruptedRun.inputStream.bufferedReader().readText()
            assertNotEquals(interruptedOutput, 0, interruptedRun.waitFor())
            assertFalse(interrupted.exists())
            assertTrue(dir.listFiles()?.none { it.name.contains(".clydevibe-restore-") } == true)
            assertNotEquals(0, run(SnapshotRestorePreview.restoreCommand(good, target.absolutePath, digest), dir).first)
            for (name in listOf("traversal", "absolute", "link", "special", "duplicate", "ancestor", "chain")) {
                val archive = File(dir, "$name.tar.gz")
                val (code, output) = run(SnapshotRestorePreview.previewCommand(archive.absolutePath), dir)
                assertNotEquals(output, 0, code)
                assertNull(SnapshotRestorePreview.reviewedHash(output))
                val badDigest = java.security.MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
                val invalidTarget = File(dir, "invalid-$name")
                assertNotEquals(0, run(SnapshotRestorePreview.restoreCommand(archive.absolutePath, invalidTarget.absolutePath, badDigest), dir).first)
                assertFalse(invalidTarget.exists())
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
