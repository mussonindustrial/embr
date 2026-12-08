package com.mussonindustrial.embr.common.resources

import com.inductiveautomation.ignition.common.project.resource.ResourcePath

val ResourcePath.pathString: String
    get() = path.toString()
