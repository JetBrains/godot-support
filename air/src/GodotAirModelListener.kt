package com.jetbrains.rider.plugins.godot.air

import com.intellij.air.frontend.prompt.api.AgentPromptDefaultContextPolicy
import com.intellij.air.frontend.prompt.api.AgentPromptInvocationData
import com.intellij.air.frontend.prompt.api.AgentPromptOverlayService
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.serviceOrNull
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.diagnostic.trace
import com.intellij.openapi.project.Project
import com.jetbrains.rd.util.lifetime.Lifetime
import com.jetbrains.rider.model.godot.frontendGodot.FrontendGodotModel
import com.jetbrains.rider.plugins.godot.rd.GodotRdModelListener

private val LOG = logger<GodotAirModelListener>()

internal class GodotAirModelListener : GodotRdModelListener {
    override fun modelStarted(project: Project, lifetime: Lifetime, model: FrontendGodotModel) {
        model.requestPrompt.advise(lifetime) {
            LOG.trace { "[GODOT RD] received requestPrompt" }
            // Hand off to Air on the UI thread while the project is open.
            ApplicationManager.getApplication().invokeLater({
                if (!project.isOpen) {
                    LOG.trace { "[GODOT RD] dropped requestPrompt: the project is closed" }
                    return@invokeLater
                }
                showPrompt(project)
            }, project.disposed)
        }
    }

    private fun showPrompt(project: Project) {
        // Open the overlay without adding context from the Rider editor.
        val overlayService = project.serviceOrNull<AgentPromptOverlayService>()
        if (overlayService == null) {
            LOG.info("No AgentPromptOverlayService found for the prompt overlay requested from the Godot editor.")
            return
        }
        overlayService.show(
            AgentPromptInvocationData(
                project = project,
                actionId = "Godot.Air.RequestPrompt",
                actionText = null,
                actionPlace = null,
                invokedAtMs = System.currentTimeMillis(),
                defaultContextPolicy = AgentPromptDefaultContextPolicy.NO_IMPLICIT_CONTEXT,
            ),
        )
    }
}
