package com.mussonindustrial.ignition.embr.periscope.resources

import com.inductiveautomation.ignition.common.project.resource.ProjectResource
import com.mussonindustrial.ignition.embr.periscope.component.ReactComponentDelegateScript

class ClientResourceSnapshot(
    val hash: String,
    val resourcesByPath: Map<String, ProjectResource>,
    val componentOwners: Map<String, String>,
    val delegateScriptsByComponent: Map<String, ReactComponentDelegateScript>,
) {

    val resources: Collection<ProjectResource>
        get() = resourcesByPath.values
}
