package com.mussonindustrial.ignition.embr.periscope.resources

import com.inductiveautomation.ignition.common.resourcecollection.Resource
import com.mussonindustrial.ignition.embr.periscope.component.ReactComponentDelegateScript

class ClientResourceSnapshot(
    val hash: String,
    val resourcesByPath: Map<String, Resource>,
    val componentOwners: Map<String, String>,
    val delegateScriptsByComponent: Map<String, ReactComponentDelegateScript>,
) {

    val resources: Collection<Resource>
        get() = resourcesByPath.values
}
