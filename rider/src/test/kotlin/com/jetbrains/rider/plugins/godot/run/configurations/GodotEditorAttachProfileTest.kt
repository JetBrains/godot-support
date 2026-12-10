package com.jetbrains.rider.plugins.godot.run.configurations

import com.intellij.execution.process.ProcessInfo
import com.intellij.icons.AllIcons
import com.jetbrains.rider.model.debuggerHelper.PlatformArchitecture
import com.jetbrains.rider.test.annotations.Subsystem
import com.jetbrains.rider.test.annotations.report.ChecklistItem
import com.jetbrains.rider.test.reporting.SubsystemConstants
import com.jetbrains.rider.test.shared.constants.TeamCityTags
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

@Subsystem(SubsystemConstants.GODOT)
@Tag(TeamCityTags.Plugins.Godot.General)
class GodotEditorAttachProfileTest {
    @Test
    @ChecklistItem("Debug", "Godot editor", "Attach to Godot editor looks like Attach to Process")
    fun `profile name and icon match attach to process`() {
        val processInfo = ProcessInfo(12345, "Godot", "Godot.exe", "")
        val profile = GodotEditorAttachProfile(processInfo, PlatformArchitecture.X64, {}, {})

        assertEquals("12345:Godot", profile.name)
        assertSame(AllIcons.Actions.StartDebugger, profile.icon)
    }
}
