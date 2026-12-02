package com.jetbrains.rider.plugins.godot.rd

import com.intellij.openapi.project.Project
import com.jetbrains.rd.util.lifetime.Lifetime
import com.jetbrains.rider.model.godot.frontendGodot.FrontendGodotModel
import org.jetbrains.annotations.ApiStatus

/**
 * Receives each new Godot RD model on the RD scheduler thread, before the model delivers its first message from Godot.
 * The lifetime ends when the connection attempt ends, for example when a new attempt replaces the model or when the project closes.
 * A socket reconnect keeps the model and its lifetime.
 */
@ApiStatus.Internal
fun interface GodotRdModelListener {
    fun modelStarted(project: Project, lifetime: Lifetime, model: FrontendGodotModel)
}
