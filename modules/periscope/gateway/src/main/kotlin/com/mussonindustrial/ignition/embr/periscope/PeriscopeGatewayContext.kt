package com.mussonindustrial.ignition.embr.periscope

import com.codahale.metrics.health.HealthCheckRegistry
import com.inductiveautomation.ignition.gateway.model.DiagnosticsManager
import com.inductiveautomation.ignition.gateway.model.GatewayContext
import com.inductiveautomation.ignition.gateway.model.TelemetryManager
import com.inductiveautomation.perspective.common.PerspectiveModule
import com.inductiveautomation.perspective.gateway.GatewayHook
import com.inductiveautomation.perspective.gateway.api.PerspectiveContext
import com.inductiveautomation.perspective.gateway.model.PageModel
import com.mussonindustrial.embr.gateway.EmbrGatewayContext
import com.mussonindustrial.embr.gateway.EmbrGatewayContextImpl
import com.mussonindustrial.embr.perspective.common.component.addResourcesTo
import com.mussonindustrial.embr.perspective.common.component.removeResourcesFrom
import com.mussonindustrial.embr.perspective.gateway.component.JavaScriptProxyableComponentModelDelegate
import com.mussonindustrial.embr.perspective.gateway.component.asGatewayComponent
import com.mussonindustrial.embr.perspective.gateway.component.registerComponent
import com.mussonindustrial.embr.perspective.gateway.component.removeComponent
import com.mussonindustrial.embr.perspective.gateway.reflect.ViewLoader
import com.mussonindustrial.embr.perspective.gateway.routes.AssetHandler
import com.mussonindustrial.embr.perspective.gateway.session.PerspectiveSessionMonitor
import com.mussonindustrial.embr.servlets.ModuleServletManager
import com.mussonindustrial.ignition.embr.periscope.component.ReactComponentDefaultsManager
import com.mussonindustrial.ignition.embr.periscope.component.ReactComponentModelDelegate
import com.mussonindustrial.ignition.embr.periscope.component.ReactComponentTypeRegistry
import com.mussonindustrial.ignition.embr.periscope.component.embedding.*
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResourceChangeNotifier
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResourceManager
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResourceManifestBuilder
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResourceSnapshotManager
import com.mussonindustrial.ignition.embr.periscope.resources.ClientRuntimeHash
import com.mussonindustrial.ignition.embr.periscope.resources.ComponentResource
import com.mussonindustrial.ignition.embr.periscope.resources.CssModuleResource
import com.mussonindustrial.ignition.embr.periscope.resources.TypeScriptResource
import java.util.WeakHashMap

class PeriscopeGatewayContext(private val context: GatewayContext) :
    EmbrGatewayContext by EmbrGatewayContextImpl(context) {
    companion object {
        lateinit var instance: PeriscopeGatewayContext
    }

    val servletManager = ModuleServletManager(context.webResourceManager, "/embr/periscope")
    val clientResourceManager = ClientResourceManager()
    val clientResourceManifestBuilder = ClientResourceManifestBuilder(clientResourceManager)

    val perspectiveContext: GatewayHook.PerspectiveGatewayContext
    val sessionMonitor: PerspectiveSessionMonitor
    private val components =
        listOf(
            EmbeddedView.asGatewayComponent { EmbeddedViewModelDelegate(it) },
            FlexRepeater.asGatewayComponent { FlexRepeaterModelDelegate(it) },
            JsonView.asGatewayComponent { JsonViewModelDelegate(it) },
            Portal.asGatewayComponent(),
            Swiper.asGatewayComponent { JavaScriptProxyableComponentModelDelegate(it) },
            React.asGatewayComponent { JavaScriptProxyableComponentModelDelegate(it) },
        )

    private val clientResourceDefinitions =
        listOf(
            CssModuleResource.Descriptor,
            TypeScriptResource.Descriptor,
            ComponentResource.Descriptor,
        )

    init {
        instance = this
        perspectiveContext =
            PerspectiveContext.get(context) as GatewayHook.PerspectiveGatewayContext
        sessionMonitor = PerspectiveSessionMonitor(perspectiveContext)
    }

    val componentDefaultsManager = ReactComponentDefaultsManager(perspectiveContext)
    val assetHandler = AssetHandler(javaClass, PeriscopeComponents.REQUIRED_RESOURCES)

    private val clientRuntimeHash = ClientRuntimeHash(moduleManager, assetHandler)

    val clientResourceSnapshotManager =
        ClientResourceSnapshotManager(
            context.projectManager,
            clientRuntimeHash,
            ClientResourceChangeNotifier(sessionMonitor),
        )
    private val reactComponentTypeRegistry =
        ReactComponentTypeRegistry(perspectiveContext, context.projectManager) {
            ReactComponentModelDelegate(
                it,
                componentDefaultsManager,
                clientResourceSnapshotManager,
            )
        }
    private val projectLifecycles =
        listOf(
            clientResourceSnapshotManager,
            reactComponentTypeRegistry,
        )
    private val viewLoaders = WeakHashMap<PageModel, ViewLoader>()

    fun getViewLoader(pageModel: PageModel): ViewLoader {
        viewLoaders[pageModel]?.apply {
            return this
        }

        val newViewLoader = ViewLoader(pageModel)
        viewLoaders[pageModel] = newViewLoader
        return newViewLoader
    }

    fun registerComponents() {
        components.forEach { perspectiveContext.registerComponent(it) }
    }

    fun removeComponents() {
        components.forEach { perspectiveContext.removeComponent(it) }
    }

    fun applyAssetVersions() {
        assetHandler.applyVersionHashes()
    }

    fun injectResources() {
        perspectiveContext.componentRegistry.addResourcesTo(
            PeriscopeComponents.REQUIRED_RESOURCES,
        ) {
            it.moduleId() == PerspectiveModule.MODULE_ID
        }
    }

    fun removeResources() {
        perspectiveContext.componentRegistry.removeResourcesFrom(
            PeriscopeComponents.REQUIRED_RESOURCES,
        ) {
            it.moduleId() == PerspectiveModule.MODULE_ID
        }
    }

    fun registerClientResourceDefinitions() {
        clientResourceDefinitions.forEach { clientResourceManager.register(it) }
    }

    fun startupProjectLifecycles() {
        projectLifecycles.forEach { it.startup() }
    }

    fun shutdownProjectLifecycles() {
        projectLifecycles.forEach { it.shutdown() }
    }

    fun startupReactComponentDefaults() {
        componentDefaultsManager.startup()
    }

    fun shutdownReactComponentDefaults() {
        componentDefaultsManager.shutdown()
    }

    fun removeReactComponents() {
        reactComponentTypeRegistry.clear()
    }

    fun removeServlets() {
        servletManager.removeAllServlets()
    }

    override fun getHealthCheckRegistry(): HealthCheckRegistry? {
        return super.getHealthCheckRegistry()
    }

    override fun getTelemetryManager(): TelemetryManager? {
        return super.getTelemetryManager()
    }

    override fun getDiagnosticsManager(): DiagnosticsManager? {
        return super.getDiagnosticsManager()
    }
}
