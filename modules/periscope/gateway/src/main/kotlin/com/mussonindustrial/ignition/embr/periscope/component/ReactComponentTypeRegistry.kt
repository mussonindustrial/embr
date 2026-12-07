package com.mussonindustrial.ignition.embr.periscope.component

import com.inductiveautomation.ignition.common.model.ApplicationScope
import com.inductiveautomation.ignition.common.resourcecollection.Resource
import com.inductiveautomation.ignition.common.resourcecollection.ResourceFilter
import com.inductiveautomation.ignition.common.resourcecollection.ResourceId
import com.inductiveautomation.ignition.common.resourcecollection.ResourcePath
import com.inductiveautomation.ignition.common.resourcecollection.RuntimeResourceCollection
import com.inductiveautomation.ignition.gateway.project.ProjectManager
import com.inductiveautomation.ignition.gateway.resourcecollection.ResourceCollectionLifecycle
import com.inductiveautomation.ignition.gateway.resourcecollection.ResourceCollectionLifecycleFactory
import com.inductiveautomation.perspective.gateway.api.ComponentModelDelegateFactory
import com.inductiveautomation.perspective.gateway.api.PerspectiveContext
import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResource
import com.mussonindustrial.ignition.embr.periscope.resources.ComponentAttributes
import com.mussonindustrial.ignition.embr.periscope.resources.ComponentResource
import com.mussonindustrial.ignition.embr.periscope.resources.pathString
import java.util.concurrent.ConcurrentHashMap
import kotlin.jvm.optionals.getOrNull

class ReactComponentTypeRegistry(
    private val perspectiveContext: PerspectiveContext,
    projectManager: ProjectManager,
    private val delegateFactory: ComponentModelDelegateFactory,
) : ResourceCollectionLifecycleFactory<ResourceCollectionLifecycle>(projectManager) {

    private val logger = this.getLoggerEx()
    private val resourceFilter =
        ResourceFilter(ApplicationScope.ALL, listOf(ReactComponents.VIEWS, ClientResource.type))
    private val componentsByProject = ConcurrentHashMap<String, Set<String>>()
    private val registrationsById = ConcurrentHashMap<String, Boolean>()

    override fun getResourceFilter(): ResourceFilter {
        return resourceFilter
    }

    override fun createLifecycle(
        collection: RuntimeResourceCollection,
    ): ResourceCollectionLifecycle {
        return ComponentTracker(collection)
    }

    fun clear() {
        componentsByProject.clear()
        updateRegistry()
    }

    private fun updateRegistry() {
        val usedComponents = componentsByProject.values.flatten()
        (usedComponents + registrationsById.keys).distinct().forEach { updateRegistration(it) }
    }

    private fun updateRegistration(id: String) {
        registrationsById.compute(id) { _, registered ->
            val isUsed = componentsByProject.values.any { id in it }
            val isRegistered = registered != null

            when {
                isUsed && !isRegistered -> if (registerComponent(id)) true else null
                !isUsed && isRegistered -> {
                    removeComponent(id)
                    null
                }
                else -> registered
            }
        }
    }

    private fun registerComponent(id: String): Boolean {
        logger.debug("Registering React Component '$id'.")

        val descriptor = ReactComponents.createDescriptor(id)
        return try {
            perspectiveContext.componentRegistry.registerComponent(descriptor)
            perspectiveContext.componentModelDelegateRegistry.register(
                descriptor.id(),
                delegateFactory,
            )
            true
        } catch (e: Exception) {
            logger.warn("Failed to register React Component '$id'.", e)
            perspectiveContext.componentRegistry.removeComponent(descriptor.id())
            false
        }
    }

    private fun removeComponent(id: String) {
        logger.debug("Removing React Component '$id'.")

        val type = ReactComponents.getType(id)
        try {
            perspectiveContext.componentRegistry.removeComponent(type)
            perspectiveContext.componentModelDelegateRegistry.remove(type)
        } catch (e: Exception) {
            logger.warn("Failed to remove React Component '$id'.", e)
        }
    }

    private inner class ComponentTracker(private val collection: RuntimeResourceCollection) :
        ResourceCollectionLifecycle(collection) {

        private val componentsByResource = ConcurrentHashMap<ResourcePath, Set<String>>()
        private var absentComponents = emptySet<String>()

        override fun onStartup(resources: List<Resource>) {
            readResources(resources)
        }

        override fun onShutdown(resourceIds: List<ResourceId>) {
            componentsByProject.remove(collection.name)
            updateRegistry()
        }

        override fun onResourcesCreated(resources: List<Resource>) {
            readResources(resources)
        }

        override fun onResourcesModified(resources: List<Resource>) {
            readResources(resources)
        }

        override fun onResourcesDeleted(resources: List<ResourceId>) {
            resources.forEach { componentsByResource.remove(it.resourcePath) }
            updateProject()
        }

        private fun readResources(resources: List<Resource>) {
            resources.forEach { componentsByResource[it.resourcePath] = findComponents(it) }
            updateProject()
        }

        private fun findComponents(resource: Resource): Set<String> {
            return when (resource.resourceType) {
                ReactComponents.VIEWS -> findUsedComponents(resource)
                else -> findDefinedComponent(resource)
            }
        }

        private fun findUsedComponents(view: Resource): Set<String> {
            val data = view.getData(ReactComponents.VIEW_FILE).getOrNull() ?: return emptySet()
            val viewJson = data.bytesAsString ?: return emptySet()
            return ReactComponents.findUsedComponents(viewJson).toSet()
        }

        private fun findDefinedComponent(resource: Resource): Set<String> {
            if (ClientResource.getType(resource) != ComponentResource.type) {
                return emptySet()
            }

            val attributes = ComponentAttributes.fromResource(resource)
            return if (attributes.hasValidId) setOf(attributes.id) else emptySet()
        }

        private fun findViewsByAbsentComponent(): Map<String, List<String>> {
            val (views, definitions) =
                componentsByResource.entries.partition {
                    it.key.resourceType == ReactComponents.VIEWS
                }
            val defined = definitions.flatMap { it.value }.toSet()

            return views
                .flatMap { (view, used) -> (used - defined).map { it to view.pathString } }
                .groupBy({ it.first }, { it.second })
        }

        private fun warnOfAbsentComponents() {
            val viewsByAbsentComponent = findViewsByAbsentComponent()

            (viewsByAbsentComponent - absentComponents).forEach { (id, views) ->
                logger.warn(
                    "Project '${collection.name}' has no React Component '$id', " +
                        "used by ${views.sorted().joinToString { "'$it'" }}.",
                )
            }
            absentComponents = viewsByAbsentComponent.keys
        }

        private fun updateProject() {
            warnOfAbsentComponents()

            val components = componentsByResource.values.flatten().toSet()
            if (componentsByProject[collection.name] == components) {
                return
            }

            componentsByProject[collection.name] = components
            updateRegistry()
        }
    }
}
