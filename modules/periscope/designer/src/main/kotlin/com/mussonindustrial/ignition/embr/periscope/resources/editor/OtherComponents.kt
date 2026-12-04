package com.mussonindustrial.ignition.embr.periscope.resources.editor

import com.inductiveautomation.ignition.common.project.resource.ProjectResource
import com.inductiveautomation.ignition.common.project.resource.ResourcePath
import com.inductiveautomation.ignition.designer.model.DesignerContext
import com.mussonindustrial.ignition.embr.periscope.resources.ComponentAttributes
import com.mussonindustrial.ignition.embr.periscope.resources.findComponentResources
import com.mussonindustrial.ignition.embr.periscope.resources.pathString

class OtherComponents(private val context: DesignerContext, private val ownPath: ResourcePath) {

    private val resources: List<ProjectResource>
        get() = context.findComponentResources().filter { it.resourcePath != ownPath }

    val palettePaths: List<List<String>>
        get() =
            resources
                .map { ComponentAttributes.fromResource(it).paletteFolders }
                .filter { it.isNotEmpty() }
                .distinct()

    fun findPathOfId(id: String): String? {
        return resources
            .find { ComponentAttributes.fromResource(it).id == id }
            ?.resourcePath
            ?.pathString
    }
}
