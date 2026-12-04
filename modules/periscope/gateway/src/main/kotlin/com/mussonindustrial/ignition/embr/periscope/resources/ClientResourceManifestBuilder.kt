package com.mussonindustrial.ignition.embr.periscope.resources

import com.inductiveautomation.ignition.common.gson.JsonArray
import com.inductiveautomation.ignition.common.gson.JsonObject
import com.inductiveautomation.ignition.common.project.resource.ProjectResource

class ClientResourceManifestBuilder(private val clientResourceManager: ClientResourceManager) {

    fun createManifest(snapshot: ClientResourceSnapshot): JsonObject {
        val resourcesArray =
            JsonArray().apply {
                snapshot.resources.mapNotNull { createEntry(it) }.forEach { add(it) }
            }

        return JsonObject().apply {
            addProperty("hash", snapshot.hash)
            add("resources", resourcesArray)
        }
    }

    private fun createEntry(resource: ProjectResource): JsonObject? {
        val clientResource = clientResourceManager.fromResource(resource) ?: return null
        val path = resource.resourcePath.pathString
        val imports = ClientResourceImports.find(path, clientResource.fileContents.compiled)

        return JsonObject().apply {
            addProperty("path", path)
            addProperty("type", clientResource.type.key)
            add("imports", createImports(imports))
            if (clientResource is ComponentResource) {
                add("component", createComponent(clientResource.attributes))
            }
        }
    }

    private fun createImports(imports: ClientResourceImports): JsonObject {
        return JsonObject().apply {
            add("resources", JsonArray().apply { imports.resources.forEach { add(it) } })
            add("modules", JsonArray().apply { imports.modules.forEach { add(it) } })
        }
    }

    private fun createComponent(attributes: ComponentAttributes): JsonObject {
        return JsonObject().apply {
            addProperty("id", attributes.id.takeIf { attributes.hasValidId }.orEmpty())
            addProperty("name", attributes.name)
        }
    }
}
