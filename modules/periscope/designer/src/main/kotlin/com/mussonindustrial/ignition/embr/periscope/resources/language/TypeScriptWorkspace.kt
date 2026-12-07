package com.mussonindustrial.ignition.embr.periscope.resources.language

import com.inductiveautomation.ignition.common.model.ApplicationScope
import com.inductiveautomation.ignition.common.project.ChangeOperation
import com.inductiveautomation.ignition.common.project.ProjectResourceListener
import com.inductiveautomation.ignition.common.project.resource.ProjectResource
import com.inductiveautomation.ignition.common.project.resource.ResourcePath
import com.inductiveautomation.ignition.designer.model.DesignerContext
import com.inductiveautomation.ignition.gateway.project.ResourceFilter
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResource
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResourceManager
import com.mussonindustrial.ignition.embr.periscope.resources.ComponentResource
import com.mussonindustrial.ignition.embr.periscope.resources.CssModuleResource
import com.mussonindustrial.ignition.embr.periscope.resources.TypeScriptResource
import com.mussonindustrial.ignition.embr.periscope.resources.pathString
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class TypeScriptWorkspace(
    private val context: DesignerContext,
    private val clientResourceManager: ClientResourceManager,
    val service: TypeScriptLanguageService,
) {

    companion object {
        const val ALL_PATHS = ""
    }

    private val openFiles = ConcurrentHashMap<String, ResourceFile>()
    private val changeListeners = CopyOnWriteArrayList<(String) -> Unit>()
    private val evaluationListeners = CopyOnWriteArrayList<() -> Unit>()

    private val listener =
        object : ProjectResourceListener {
            override fun resourcesCreated(
                projectName: String,
                changes: List<ChangeOperation.CreateResourceOperation>,
            ) = update(changes)

            override fun resourcesModified(
                projectName: String,
                changes: List<ChangeOperation.ModifyResourceOperation>,
            ) = update(changes)

            override fun resourcesDeleted(
                projectName: String,
                changes: List<ChangeOperation.DeleteResourceOperation>,
            ) = remove(changes)

            override fun getResourceFilter() =
                ResourceFilter(ApplicationScope.ALL, listOf(ClientResource.type))
        }

    fun startup() {
        context.project?.addProjectResourceListener(listener)
        loadService()
    }

    fun loadService() {
        CompletableFuture.runAsync {
            service.setTypings()
            service.setFiles(savedFiles())
            openFiles.values.forEach(service::updateFile)
            service.warmUp()
            changeListeners.forEach { it(ALL_PATHS) }
        }
    }

    fun shutdown() {
        context.project?.removeProjectResourceListener(listener)
    }

    fun addChangeListener(listener: (path: String) -> Unit) {
        changeListeners += listener
    }

    fun removeChangeListener(listener: (path: String) -> Unit) {
        changeListeners -= listener
    }

    fun addEvaluationListener(listener: () -> Unit) {
        evaluationListeners += listener
    }

    fun removeEvaluationListener(listener: () -> Unit) {
        evaluationListeners -= listener
    }

    fun notifyEvaluated() {
        evaluationListeners.forEach { it() }
    }

    fun update(file: ResourceFile) {
        openFiles[file.path] = file
        notifyChanged(listOf(file.path), service.updateFile(file))
    }

    fun close(path: String) {
        openFiles.remove(path)
        val saved = context.project?.getResource(ResourcePath(ClientResource.type, path))
        val file = saved?.orElse(null)?.toResourceFile()
        notifyChanged(
            listOf(path),
            if (file == null) service.removeFile(path) else service.updateFile(file),
        )
    }

    private fun update(changes: List<ChangeOperation>) {
        val files =
            changes
                .mapNotNull { ChangeOperation.getResourceFromChange(it)?.toResourceFile() }
                .filter { !openFiles.containsKey(it.path) }
        notifyChanged(files.map { it.path }, *files.map(service::updateFile).toTypedArray())
    }

    private fun remove(changes: List<ChangeOperation>) {
        val paths =
            changes
                .mapNotNull {
                    ChangeOperation.getResourceIdFromChange(it)?.resourcePath?.path?.toString()
                }
                .filter { !openFiles.containsKey(it) }
        notifyChanged(paths, *paths.map(service::removeFile).toTypedArray())
    }

    private fun notifyChanged(paths: List<String>, vararg changes: CompletableFuture<*>) {
        CompletableFuture.allOf(*changes).thenRun {
            paths.forEach { path -> changeListeners.forEach { it(path) } }
        }
    }

    private fun savedFiles() =
        context.project?.getResourcesOfType(ClientResource.type).orEmpty().mapNotNull {
            it.toResourceFile()
        }

    private fun ProjectResource.toResourceFile(): ResourceFile? {
        val kind =
            when (ClientResource.getType(this)) {
                TypeScriptResource.type -> ResourceFile.TYPESCRIPT
                ComponentResource.type -> ResourceFile.COMPONENT
                CssModuleResource.type -> ResourceFile.CSS
                else -> return null
            }
        val clientResource = clientResourceManager.fromResource(this) ?: return null
        return ResourceFile(resourcePath.pathString, kind, clientResource.fileContents.source)
    }
}
