package com.mussonindustrial.ignition.embr.periscope.handlers

import com.inductiveautomation.ignition.common.gson.JsonObject
import com.inductiveautomation.ignition.gateway.dataroutes.RequestContext
import com.inductiveautomation.perspective.gateway.session.InternalSession
import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.mussonindustrial.embr.gateway.api.cacheNever
import com.mussonindustrial.embr.gateway.api.sendSuccess
import com.mussonindustrial.embr.perspective.gateway.routes.ProjectSessionRouteHandler
import com.mussonindustrial.ignition.embr.periscope.PeriscopeGatewayContext
import jakarta.servlet.http.HttpServletResponse

class ClientResourceHashHandler(private val context: PeriscopeGatewayContext) :
    ProjectSessionRouteHandler("application/json") {

    private val logger = this.getLoggerEx()

    override fun respond(
        request: RequestContext,
        response: HttpServletResponse,
        session: InternalSession,
    ) {
        val projectName = session.projectName
        logger.trace("Client resource hash request: $request")

        val snapshot =
            context.clientResourceSnapshotManager.find(projectName)
                ?: return response.sendError(
                    HttpServletResponse.SC_NOT_FOUND,
                    "Project '$projectName' not found.",
                )

        context.componentDefaultsManager.addHandler(session)

        val json = JsonObject()
        if (snapshot.resources.isNotEmpty()) {
            json.addProperty("hash", snapshot.hash)
        }

        response.cacheNever()
        response.sendSuccess(json)
    }
}
