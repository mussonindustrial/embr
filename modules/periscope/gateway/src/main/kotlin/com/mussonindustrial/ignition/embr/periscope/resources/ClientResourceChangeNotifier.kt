package com.mussonindustrial.ignition.embr.periscope.resources

import com.inductiveautomation.ignition.common.gson.JsonObject
import com.inductiveautomation.perspective.gateway.model.MessageChannelException
import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.mussonindustrial.embr.perspective.gateway.session.PerspectiveSessionMonitor

class ClientResourceChangeNotifier(private val sessionMonitor: PerspectiveSessionMonitor) {

    companion object {
        const val PROTOCOL = "periscope-client-resource-refresh"
    }

    private val logger = this.getLoggerEx()

    fun notifyClients(projectName: String) {
        sessionMonitor.getSessionsForProject(projectName).forEach { session ->
            session.pages.forEach { page ->
                try {
                    page.send(PROTOCOL, JsonObject())
                } catch (e: MessageChannelException) {
                    logger.debug(
                        "Skipped client resource refresh for a page without a channel: ${e.message}",
                    )
                } catch (e: Exception) {
                    logger.warn("Failed to send a client resource refresh to a page.", e)
                }
            }
        }
    }
}
