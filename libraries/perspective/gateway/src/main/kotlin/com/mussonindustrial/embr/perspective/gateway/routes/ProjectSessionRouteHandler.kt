package com.mussonindustrial.embr.perspective.gateway.routes

import com.inductiveautomation.ignition.gateway.dataroutes.RequestContext
import com.inductiveautomation.perspective.gateway.session.InternalSession
import com.mussonindustrial.embr.perspective.gateway.reflect.PerspectiveRoutes
import jakarta.servlet.http.HttpServletResponse
import kotlin.jvm.optionals.getOrNull

abstract class ProjectSessionRouteHandler(contentType: String? = null) :
    SessionRouteHandler(contentType) {

    companion object {
        const val PROJECT_NAME = "project_name"
    }

    final override fun respond(request: RequestContext, response: HttpServletResponse) {
        val projectName =
            request.getParameter(PROJECT_NAME)
                ?: return response.sendError(
                    HttpServletResponse.SC_BAD_REQUEST,
                    "Missing project name.",
                )

        val session =
            findProjectSession(request, projectName)
                ?: return response.sendError(
                    HttpServletResponse.SC_NOT_FOUND,
                    "Project '$projectName' not found.",
                )

        respond(request, response, session)
    }

    protected abstract fun respond(
        request: RequestContext,
        response: HttpServletResponse,
        session: InternalSession,
    )

    private fun findProjectSession(request: RequestContext, projectName: String): InternalSession? {
        val sessions = PerspectiveRoutes.getSession(request.request) ?: return null
        return sessions.findProjectSession(projectName).getOrNull()
    }
}
