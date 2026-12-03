package com.jetbrains.godot.gdscript.library

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.application.readAction
import com.intellij.openapi.util.Version
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.local.FileWatcherNotificationSink
import com.intellij.openapi.vfs.local.PluggableFileWatcher
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.NewVirtualFile
import com.intellij.openapi.vfs.newvfs.RefreshQueue
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.common.timeoutRunBlocking
import com.intellij.testFramework.junit5.TestApplication
import com.jetbrains.godot.gdscript.GdSdkFixture
import com.jetbrains.godot.gdscript.gdSdkFixture
import com.jetbrains.rider.test.annotations.Subsystem
import com.jetbrains.rider.test.annotations.report.ChecklistItems
import com.jetbrains.rider.test.reporting.SubsystemConstants
import gdscript.embeddedDocs.GdCoreDocPipeline
import gdscript.library.GdCoreSdkService
import gdscript.library.GdLibraryManager
import gdscript.library.GdSdkDocsTracker
import gdscript.library.GdSdkIntegrityValidator
import gdscript.library.GdSdkPathManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.DeflaterOutputStream
import kotlin.time.Duration.Companion.milliseconds

/**
 * Tests cache reuse, publication, and serialization of the shared core documentation.
 *
 * The test body runs off the EDT, because the service suspends on a VFS refresh that needs a free EDT.
 */
@Subsystem(SubsystemConstants.GODOT)
@ChecklistItems(["GDScript/SDK"])
@TestApplication
class GdCoreSdkServiceTest {

    private val gd: GdSdkFixture by gdSdkFixture("gdscript/embeddedDocs")

    // A version that no real Godot build uses, so the test cannot disturb a real documentation set.
    private val version: Version = Version.parseVersion("99.7")!!

    private val coreSdkDir: Path get() = GdSdkPathManager.getCoreSdkDir(version)
    private val stampFile: Path get() = GdSdkPathManager.getCoreSdkStampFile(version)

    private lateinit var binary: Path

    @BeforeEach
    fun setUp() {
        removeCoreDirectory()
        binary = Files.createTempFile("gd-core-service", ".bin")
        Files.write(binary, ByteArray(512) { 0x55 } + zlib(fixtureBlob()))
    }

    @AfterEach
    fun tearDown() {
        Files.deleteIfExists(binary)
        removeCoreDirectory()
    }

    @Test
    fun testWritesTheStampOnlyAfterTheSetIsVisible() = runBlocking {
        // The empty directory enters the VFS first, and its child list loads, so the refresh inside the
        // service compares an empty list with four files and reports a create event for each one.
        Files.createDirectories(coreSdkDir)
        val vfsDirectory = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(coreSdkDir)
        assertNotNull(vfsDirectory, "The core directory must enter the VFS.")
        assertEquals(0, vfsDirectory!!.children.size, "The core directory must start empty.")

        val stamp = GdSdkIntegrityValidator.coreStamp(version, binary)!!
        val running = AtomicReference<Job?>(null)
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        // The VFS path uses '/' on every OS, so it matches the event paths also on Windows.
        val directoryPath = vfsDirectory.path
        ApplicationManager.getApplication().messageBus.connect(gd.testRootDisposable)
            .subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
                override fun after(events: List<VFileEvent>) {
                    // The event arrives while the service makes the new set visible, which is after the
                    // write and before the stamp. A cancellation here must leave the stamp invalid.
                    val matched = events.map { it.path }.filter { it == directoryPath || it.startsWith("$directoryPath/") }
                    if (matched.isEmpty()) return
                    seen.addAll(matched)
                    running.get()?.cancel()
                }
            })

        // The join happens outside withTimeout, so a blocking uncancellable call can outlive the timeout.
        val deferred = async(Dispatchers.Default) { GdCoreSdkService.getInstance().ensureCoreDocs(version, binary) }
        running.set(deferred)

        var cancelled = false
        try {
            withTimeout(TIMEOUT_MILLIS.milliseconds) { deferred.await() }
        }
        catch (e: TimeoutCancellationException) {
            throw e
        }
        catch (_: CancellationException) {
            cancelled = true
        }

        assertTrue(cancelled, "The run must be cancelled while the new set becomes visible. Seen events: $seen")
        assertTrue(Files.exists(coreSdkDir.resolve("Node.xml")), "The write must have happened, or the test misses the window.")
        assertFalse(
            GdSdkIntegrityValidator.hasValidCoreStamp(stampFile, stamp),
            "A cancelled run must leave the stamp invalid, so a later run retries.",
        )
    }

    @Test
    fun testTwoConcurrentCallsSerialize() = runBlocking {
        val stamp = GdSdkIntegrityValidator.coreStamp(version, binary)!!
        assertFalse(GdSdkIntegrityValidator.hasValidCoreStamp(stampFile, stamp))

        val results = withTimeout(TIMEOUT_MILLIS.milliseconds) {
            val first = async(Dispatchers.Default) { GdCoreSdkService.getInstance().ensureCoreDocs(version, binary) }
            val second = async(Dispatchers.Default) { GdCoreSdkService.getInstance().ensureCoreDocs(version, binary) }
            listOf(first.await(), second.await())
        }

        // One call writes the set and the stamp. The other waits for the lock and then sees the valid stamp.
        assertEquals(1, results.count { it == GdCoreSdkService.Result.WRITTEN }, "Exactly one call must write: $results")
        assertEquals(1, results.count { it == GdCoreSdkService.Result.UP_TO_DATE }, "Exactly one call must find the set up to date: $results")
        assertTrue(GdSdkIntegrityValidator.hasValidCoreStamp(stampFile, stamp))
    }

    @Test
    fun testADegradedExtractionNeverRefusesForever() {
        // A refusal that depends only on the binary and the directory repeats for good, because nothing
        // clears either one. This set of four files also breaks any threshold that rounds below one.
        Files.createDirectories(coreSdkDir)
        val existing = (1..4).map { coreSdkDir.resolve("Stale$it.xml") }
        existing.forEach { Files.writeString(it, "<class name=\"stale\"/>") }

        runBlocking {
            withDegradedBinary { degraded ->
                val first = withTimeout(TIMEOUT_MILLIS.milliseconds) {
                    GdCoreSdkService.getInstance().ensureCoreDocs(version, degraded)
                }
                val second = withTimeout(TIMEOUT_MILLIS.milliseconds) {
                    GdCoreSdkService.getInstance().ensureCoreDocs(version, degraded)
                }

                assertEquals(GdCoreSdkService.Result.WRITTEN, first, "The first run must publish what it has.")
                assertEquals(GdCoreSdkService.Result.UP_TO_DATE, second, "The second run must find the stamp valid, so no run repeats the scan.")
                assertTrue(existing.all { Files.exists(it) }, "The earlier files must stay.")
                assertTrue(Files.exists(coreSdkDir.resolve("Node.xml")))
            }
        }
    }

    @Test
    fun testDoctoolDocsRetryTheBinaryButNotTheDoctool() = timeoutRunBlocking {
        val fullBytes = zlib(fixtureBlob())
        Files.write(binary, ByteArray(fullBytes.size) { 0x55 })
        val originalTime = Files.getLastModifiedTime(binary)
        var calls = 0
        val validBinary = Files.createTempFile("gd-core-valid", ".bin")
        val fallback: suspend (Path) -> GdCoreDocPipeline.Outcome = {
            calls++
            GdCoreDocPipeline.build(validBinary)
        }
        val service = GdCoreSdkService()

        try {
            Files.write(validBinary, fullBytes)
            assertErrorLogged {
                assertEquals(GdCoreSdkService.Result.WRITTEN, service.ensureCoreDocs(version, binary, fallback))
            }
            assertEquals(GdCoreSdkService.Result.UP_TO_DATE, service.ensureCoreDocs(version, binary, fallback))
            assertEquals(1, calls, "A matching doctool stamp must not run the doctool again.")
            assertTrue(Files.readString(stampFile).contains("method=doctool"))

            // Keep the stamp identity when restoring the valid binary.
            Files.write(binary, fullBytes)
            Files.setLastModifiedTime(binary, originalTime)
            assertEquals(GdCoreSdkService.Result.WRITTEN, service.ensureCoreDocs(version, binary, fallback))
            assertEquals(1, calls, "A successful binary retry must not run the doctool.")
            assertTrue(Files.readString(stampFile).contains("method=binary"))
        }
        finally {
            Files.deleteIfExists(validBinary)
        }
    }

    @Test
    fun testBinaryRejectionRunsTheDoctoolWithUsableStaleDocs() = timeoutRunBlocking {
        val oldStamp = GdSdkIntegrityValidator.coreStamp(version, binary)!!
        val oldDocs = installOldDocs(oldStamp)
        Files.writeString(binary, "no embedded docs")
        val rejected = GdCoreDocPipeline.Outcome.Rejected(GdCoreDocPipeline.Outcome.RejectReason.NO_CANDIDATE_FOUND)
        val ready = GdCoreDocPipeline.Outcome.Ready(
            GdCoreDocPipeline.REQUIRED_CLASS_NAMES.map {
                GdCoreDocPipeline.ClassFile("$it.xml", "<class name=\"$it\"/>".toByteArray())
            }.sortedBy { it.fileName },
            candidateCount = 4,
            sweepStale = true,
        )

        val service = GdCoreSdkService()
        assertErrorLogged {
            assertEquals(GdCoreSdkService.Result.FAILED, service.ensureCoreDocs(version, binary) { rejected })
        }
        assertEquals("old docs", Files.readString(oldDocs))
        assertEquals(oldStamp.serialize(), Files.readString(stampFile))

        assertErrorLogged {
            assertEquals(GdCoreSdkService.Result.WRITTEN, service.ensureCoreDocs(version, binary) { ready })
        }
        assertEquals("<class name=\"Node\"/>", Files.readString(oldDocs))
        assertEquals(GdSdkIntegrityValidator.CoreDocsMethod.DOCTOOL, GdSdkIntegrityValidator.readCoreMethod(stampFile))
        val cached = service.ensureCoreDocs(version, binary) { error("The doctool must not run for a matching stamp.") }
        assertEquals(GdCoreSdkService.Result.UP_TO_DATE, cached)
    }

    @Test
    fun testCleanBinaryReplacesTheSetInAnUnwatchedCachedFolder() = timeoutRunBlocking {
        val root = prepareCleanCachedCoreFolder()

        assertEquals(GdCoreSdkService.Result.WRITTEN, GdCoreSdkService.getInstance().ensureCoreDocs(version, binary))
        assertFalse(Files.exists(coreSdkDir.resolve("Stale.xml")))
        assertEquals(
            GdCoreDocPipeline.REQUIRED_CLASS_NAMES.map { "$it.xml" }.toSet(),
            readAction { root.children.map { it.name }.toSet() },
        )
    }

    @Test
    fun testManagerRefreshesTheCoreFolderWithoutAnExecutable(@TempDir projectBasePath: Path) = timeoutRunBlocking {
        val root = prepareCleanCachedCoreFolder()
        val project = gd.project

        GdLibraryManager.generateSdkIfNeeded(version, project, godotPath = null, projectBasePath)

        assertCoreFileIsVisible(root)

        // The next load reuses the same docs and has no file changes to report.
        val tracker = GdSdkDocsTracker.getInstance(project)
        val count = tracker.modificationCount
        GdLibraryManager.generateSdkIfNeeded(version, project, godotPath = null, projectBasePath)

        assertEquals(count + 1, tracker.modificationCount, "A core refresh without file changes must still move the doc tracker.")
    }

    private suspend fun assertCoreFileIsVisible(root: NewVirtualFile) {
        assertEquals(setOf("Stale.xml", "Node.xml"), readAction { root.cachedChildren.map { it.name }.toSet() })
    }

    private suspend fun prepareCleanCachedCoreFolder(): NewVirtualFile {
        // Keep the watcher operational but do not report changes for the core folder.
        val watcher = object : PluggableFileWatcher() {
            override fun initialize(notificationSink: FileWatcherNotificationSink) = Unit
            override fun dispose() = Unit
            override fun isOperational(): Boolean = true
            override fun isSettingRoots(): Boolean = false
            override fun setWatchRoots(recursive: List<String>, flat: List<String>, shuttingDown: Boolean) = Unit
            override fun startup() = Unit
            override fun shutdown() = Unit
        }
        ExtensionTestUtil.maskExtensions(PluggableFileWatcher.EP_NAME, listOf(watcher), gd.testRootDisposable, fireEvents = false)

        Files.createDirectories(coreSdkDir)
        Files.writeString(coreSdkDir.resolve("Stale.xml"), "<class name=\"Stale\"/>")
        val root = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(coreSdkDir) as NewVirtualFile
        readAction {
            val stale = root.children.single() as NewVirtualFile
            assertEquals("Stale.xml", stale.name)
            stale.markClean()
            root.markClean()
        }

        // A recursive refresh alone must leave the disk-only file hidden.
        Files.writeString(coreSdkDir.resolve("Node.xml"), "<class name=\"Node\"/>")
        RefreshQueue.getInstance().refresh(true, listOf(root))
        readAction {
            assertFalse(root.isDirty, "The core folder must start clean.")
            assertEquals(listOf("Stale.xml"), root.cachedChildren.map { it.name })
        }

        return root
    }

    private fun installOldDocs(stamp: GdSdkIntegrityValidator.CoreStamp): Path {
        Files.createDirectories(coreSdkDir)
        for (name in GdCoreDocPipeline.REQUIRED_CLASS_NAMES) {
            Files.writeString(coreSdkDir.resolve("$name.xml"), "old docs")
        }
        GdSdkIntegrityValidator.writeCoreStamp(stampFile, stamp)
        return coreSdkDir.resolve("Node.xml")
    }

    /** A binary whose blob holds the four required classes plus one stream that the splitter refuses. */
    private inline fun withDegradedBinary(action: (Path) -> Unit) {
        val degraded = Files.createTempFile("gd-core-service-degraded", ".bin")
        try {
            val malformed = "<class name=\"Broken\"> and this is not a document".toByteArray()
            Files.write(degraded, zlib(fixtureBlob()) + zlib(malformed))
            action(degraded)
        }
        finally {
            Files.deleteIfExists(degraded)
        }
    }

    private fun removeCoreDirectory() {
        Files.deleteIfExists(stampFile)
        if (!Files.exists(coreSdkDir)) return
        Files.walk(coreSdkDir).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(coreSdkDir)
    }

    private fun fixtureBlob(): ByteArray = Files.readAllBytes(testDataPath("gdscript/embeddedDocs/coreDocsBlob.xml"))

    private fun zlib(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { result ->
        DeflaterOutputStream(result).use { it.write(bytes) }
    }.toByteArray()

    private fun testDataPath(relativePath: String): Path {
        val home = PathManager.getHomeDirFor(javaClass)
        if (home != null) return home.resolve("dotnet/Plugins/godot-support/gdscript/src/test/testData").resolve(relativePath)
        return PathManager.getPluginsDir().parent.parent.parent.parent.parent.resolve("src/test/testData").resolve(relativePath)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 60_000L
    }
}
