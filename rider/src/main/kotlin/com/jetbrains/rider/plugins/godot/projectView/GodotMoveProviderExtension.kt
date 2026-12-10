package com.jetbrains.rider.plugins.godot.projectView

import com.intellij.openapi.project.Project
import com.jetbrains.rider.godot.community.utils.GodotCommunityUtil
import com.jetbrains.rider.projectView.moveProviders.extensions.MoveProviderExtension
import java.nio.file.Path
import kotlin.io.path.extension

/**
 * Leaves the nested `.uid` file out of a copy of a Godot file.
 * A copied `.uid` file gives Godot two resources with the same UID. Godot makes a new `.uid` file for the copy.
 */
class GodotMoveProviderExtension(project: Project) : MoveProviderExtension(project) {
    override fun skipNestedFileOnCopy(nestedPath: Path): Boolean =
        nestedPath.extension.equals("uid", ignoreCase = true) && GodotCommunityUtil.isGodotProject(project)
}
