package com.jetbrains.rider.plugins.godot.test.cases

import com.jetbrains.rdclient.util.idea.waitAndPump
import com.jetbrains.rider.plugins.godot.GodotProjectDiscoverer
import com.jetbrains.rider.projectView.solutionDirectoryPath
import com.jetbrains.rider.test.annotations.Subsystem
import com.jetbrains.rider.test.annotations.report.Issue
import com.jetbrains.rider.test.asserts.shouldBeFalse
import com.jetbrains.rider.test.asserts.shouldExists
import com.jetbrains.rider.test.base.PerTestSettingsTestBase
import com.jetbrains.rider.test.facades.solution.SolutionApiFacade
import com.jetbrains.rider.test.framework.advancedSettings.AdvancedSettingsList
import com.jetbrains.rider.test.reporting.SubsystemConstants
import com.jetbrains.rider.test.scriptingApi.copyItemInFileSystemExplorer
import com.jetbrains.rider.test.scriptingApi.pasteItemInFileSystemExplorer
import com.jetbrains.rider.test.scriptingApi.prepareProjectView
import com.jetbrains.rider.test.scriptingApi.refreshFileSystem
import com.jetbrains.rider.test.scriptingApi.withSolutionFromFolder
import com.jetbrains.rider.test.shared.constants.TeamCityTags
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.writeText

/**
 * A copy of a `.gd` file in the File System view must leave out the `.uid` file that the view nests under it.
 */
@Subsystem(SubsystemConstants.GODOT)
@Tag(TeamCityTags.Plugins.Godot.General)
@Issue("RIDER-145076")
class GodotCopyFileWithUidTest : PerTestSettingsTestBase() {

    override val advancedSettings: AdvancedSettingsList
        get() = AdvancedSettingsList(boolSettings = mapOf("repository.view.enabled.v3" to false))

    @Test
    fun testCopyToTheSameFolder() = withGodotProject { root ->
        copyItemInFileSystemExplorer(project, arrayOf(SOLUTION, "test.gd"))
        pasteItemInFileSystemExplorer(project, arrayOf(SOLUTION), "copy.gd")

        root.resolve("copy.gd").shouldExists()
        root.resolve("test.gd.uid").shouldExists()
        root.resolve("copy.gd.uid").exists().shouldBeFalse("The copy must not take the nested .uid file")
    }

    @Test
    fun testCopyToOtherFolder() = withGodotProject { root ->
        copyItemInFileSystemExplorer(project, arrayOf(SOLUTION, "test.gd"))
        pasteItemInFileSystemExplorer(project, arrayOf(SOLUTION, "subdirectory"))

        root.resolve("subdirectory/test.gd").shouldExists()
        root.resolve("test.gd.uid").shouldExists()
        root.resolve("subdirectory/test.gd.uid").exists().shouldBeFalse("The copy must not take the nested .uid file")
    }

    private fun withGodotProject(action: SolutionApiFacade.(Path) -> Unit) =
        withSolutionFromFolder(SOLUTION) {
            waitAndPump(godotDefaultTimeout, { GodotProjectDiscoverer.getInstance(project).mainProjectBasePathFlow.value != null }) {
                "The project must open as a Godot project"
            }
            val root = project.solutionDirectoryPath
            root.resolve("test.gd.uid").writeText("uid://b1x2y3z4w5v6\n")
            refreshFileSystem(project)
            prepareProjectView(project)
            action(root)
        }

    private companion object {
        const val SOLUTION = "GdScriptOnlyFindUsages"
    }
}
