package com.jetbrains.godot.gdscript.lsp.integration

import com.intellij.openapi.application.EDT
import com.intellij.openapi.project.Project
import com.intellij.testFramework.common.timeoutRunBlocking
import com.intellij.testFramework.junit5.TestApplication
import com.jetbrains.godot.gdscript.integration.GodotEditorFixture
import com.jetbrains.godot.gdscript.integration.GodotEditorLsp
import com.jetbrains.godot.gdscript.integration.godotEditorFixture
import com.jetbrains.rider.godot.community.utils.GodotCommunityUtil
import com.jetbrains.rider.test.annotations.Subsystem
import com.jetbrains.rider.test.annotations.report.ChecklistItems
import com.jetbrains.rider.test.reporting.SubsystemConstants
import gdscript.lsp.RunningGodotEditorDiscovery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.io.path.absolutePathString
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * Finds a real running Godot editor in the OS process list (RIDER-146103).
 *
 * The test gives the discovery the Godot executable and the project path that the IDE knows for the project.
 * The IDE reads the executable from the project metadata, which a Godot editor with a window writes.
 * The headless editor of the fixture does not write it, so the test writes it.
 */
@Subsystem(SubsystemConstants.GODOT)
@TestApplication
class RunningGodotEditorDiscoveryTest {
    private val editorFixture = godotEditorFixture(GodotEditorLsp.DISABLED, ::lspProject)

    @Test
    @ChecklistItems(["Connection to Godot editor/Running editor discovery"])
    fun testRunningEditorOfProjectIsFound() = timeoutRunBlocking(timeout = defaultLspTestTimeout) {
        val editor = editorFixture.get()
        val (basePath, godotExecutable) = editor.projectGodotPaths()

        assertEquals(
            editor.lspPort,
            RunningGodotEditorDiscovery.findRunningGodotLspPort(basePath, godotExecutable),
            "The LSP port of the running Godot editor was not found",
        )
        assertEquals(
            editor.dapPort,
            RunningGodotEditorDiscovery.findRunningGodotDapPort(basePath, godotExecutable),
            "The DAP port of the running Godot editor was not found",
        )
    }

    @Test
    @ChecklistItems(["Connection to Godot editor/Running editor discovery"])
    fun testEditorOfOtherProjectIsIgnored() = timeoutRunBlocking(timeout = defaultLspTestTimeout) {
        val editor = editorFixture.get()
        val (basePath, godotExecutable) = editor.projectGodotPaths()

        val port = RunningGodotEditorDiscovery.findRunningGodotLspPort(basePath.resolve("other"), godotExecutable)
        assertNull(port, "The discovery matched a Godot editor of another project")
    }
}

/**
 * Writes the Godot executable to the project metadata and returns the project path and the executable that
 * the IDE then knows.
 */
private suspend fun GodotEditorFixture.projectGodotPaths(): Pair<Path, Path> {
    val metadata = "[editor_metadata]\n\nexecutable_path=\"${godotExecutable.absolutePathString().replace('\\', '/')}\"\n"
    withContext(Dispatchers.EDT) {
        codeInsight.addFileToProject(PROJECT_METADATA_PATH, metadata)
    }
    val godotPaths = withTimeoutOrNull(PROJECT_PATHS_TIMEOUT) {
        var paths = project.godotPaths()
        while (paths == null) {
            delay(PROJECT_PATHS_POLL_INTERVAL)
            paths = project.godotPaths()
        }
        paths
    }
    checkNotNull(godotPaths) { "The IDE did not read the Godot executable from $PROJECT_METADATA_PATH" }
    assertEquals(projectDir, godotPaths.first, "The IDE knows another Godot project path")
    assertEquals(godotExecutable, godotPaths.second, "The IDE knows another Godot executable")
    return godotPaths
}

private fun Project.godotPaths(): Pair<Path, Path>? {
    val basePath = GodotCommunityUtil.getGodotProjectBasePath(this) ?: return null
    val godotExecutable = GodotCommunityUtil.getGodotExecutablePath(this) ?: return null
    return basePath to godotExecutable
}

private const val PROJECT_METADATA_PATH = ".godot/editor/project_metadata.cfg"
private val PROJECT_PATHS_TIMEOUT = 1.minutes
private val PROJECT_PATHS_POLL_INTERVAL = 100.milliseconds
