package com.mussonindustrial.ignition.embr.periscope.resources

import com.inductiveautomation.ignition.common.model.ApplicationScope
import com.inductiveautomation.ignition.common.project.RuntimeProject
import com.inductiveautomation.ignition.common.project.resource.ProjectResource
import com.inductiveautomation.ignition.common.project.resource.ProjectResourceId
import com.inductiveautomation.ignition.common.project.resource.ResourcePath
import com.inductiveautomation.ignition.common.script.ModuleLibrary
import com.inductiveautomation.ignition.gateway.project.ProjectLifecycle
import com.inductiveautomation.ignition.gateway.project.ProjectLifecycleFactory
import com.inductiveautomation.ignition.gateway.project.ProjectManager
import com.inductiveautomation.ignition.gateway.project.ResourceFilter
import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.mussonindustrial.embr.common.resources.pathString
import com.mussonindustrial.ignition.embr.periscope.component.ReactComponentDelegateScript
import com.mussonindustrial.ignition.embr.periscope.utils.getClientResourceHash
import java.util.concurrent.ConcurrentHashMap

class ClientResourceSnapshotManager(
    projectManager: ProjectManager,
    private val runtimeHash: ClientRuntimeHash,
    private val changeNotifier: ClientResourceChangeNotifier,
) : ProjectLifecycleFactory<ProjectLifecycle>(projectManager) {

    private val logger = this.getLoggerEx()
    private val resourceFilter =
        ResourceFilter(
            ApplicationScope.ALL,
            listOf(ClientResource.type, ModuleLibrary.RESOURCE_TYPE),
        )
    private val snapshotsByProject = ConcurrentHashMap<String, ClientResourceSnapshot>()
    private val listenersByProject = ConcurrentHashMap<String, MutableSet<() -> Unit>>()

    override fun getResourceFilter(): ResourceFilter {
        return resourceFilter
    }

    override fun createProjectLifecycle(project: RuntimeProject): ProjectLifecycle {
        return SnapshotTracker(project)
    }

    fun find(projectName: String): ClientResourceSnapshot? {
        return snapshotsByProject[projectName]
    }

    fun addListener(projectName: String, listener: () -> Unit) {
        listenersByProject
            .computeIfAbsent(projectName) { ConcurrentHashMap.newKeySet() }
            .add(listener)
    }

    fun removeListener(projectName: String, listener: () -> Unit) {
        listenersByProject[projectName]?.remove(listener)
    }

    private inner class SnapshotTracker(private val project: RuntimeProject) :
        ProjectLifecycle(project) {

        private val resourcesByPath = ConcurrentHashMap<ResourcePath, ProjectResource>()

        override fun onStartup(resources: List<ProjectResource>) {
            storeResources(resources)
            updateSnapshot()
        }

        override fun onShutdown(resourceIds: List<ProjectResourceId>) {
            snapshotsByProject.remove(project.name)
        }

        override fun onResourcesCreated(resources: List<ProjectResource>) {
            storeResources(resources)
            onChanged()
        }

        override fun onResourcesModified(resources: List<ProjectResource>) {
            storeResources(resources)
            onChanged()
        }

        override fun onResourcesDeleted(resources: List<ProjectResourceId>) {
            resources.forEach { resourcesByPath.remove(it.resourcePath) }
            onChanged()
        }

        private fun storeResources(resources: List<ProjectResource>) {
            resources
                .filter { it.resourceType == ClientResource.type }
                .forEach { resourcesByPath[it.resourcePath] = it }
        }

        private fun onChanged() {
            val previousHash = snapshotsByProject[project.name]?.hash
            updateSnapshot()
            listenersByProject[project.name]?.forEach { it() }

            if (snapshotsByProject[project.name]?.hash != previousHash) {
                changeNotifier.notifyClients(project.name)
            }
        }

        private fun updateSnapshot() {
            val resources = resourcesByPath.values.sortedBy { it.resourcePath.pathString }
            val resourcesByPath = resources.associateBy { it.resourcePath.pathString }
            val componentOwners = findComponentOwners(findComponentIds(resourcesByPath))
            val previous = snapshotsByProject[project.name]

            snapshotsByProject[project.name] =
                ClientResourceSnapshot(
                    resources.getClientResourceHash(runtimeHash.value),
                    resourcesByPath,
                    componentOwners,
                    compileDelegates(
                        componentOwners.mapValues { (_, path) -> resourcesByPath.getValue(path) },
                        previous?.delegateScriptsByComponent.orEmpty(),
                    ),
                )
        }

        private fun findComponentIds(
            resourcesByPath: Map<String, ProjectResource>,
        ): Map<String, String> {
            return resourcesByPath
                .filterValues { ClientResource.getType(it) == ComponentResource.type }
                .mapValues { (_, component) -> ComponentAttributes.fromResource(component).id }
        }

        private fun compileDelegates(
            ownersById: Map<String, ProjectResource>,
            previous: Map<String, ReactComponentDelegateScript>,
        ): Map<String, ReactComponentDelegateScript> {
            return ownersById
                .mapNotNull { (id, component) ->
                    compileDelegate(component, previous[id])?.let { id to it }
                }
                .toMap()
        }

        private fun compileDelegate(
            component: ProjectResource,
            previous: ReactComponentDelegateScript?,
        ): ReactComponentDelegateScript? {
            val path = component.resourcePath.pathString
            val source = ComponentResource.getDelegate(component)
            if (!ComponentResource.isDelegateEnabled(component) || source.isBlank()) {
                return null
            }
            if (previous != null && previous.path == path && previous.source == source) {
                return previous
            }

            return try {
                ReactComponentDelegateScript(path, source)
            } catch (e: Exception) {
                logger.warn("Failed to compile the delegate of '$path'.", e)
                null
            }
        }
    }
}
