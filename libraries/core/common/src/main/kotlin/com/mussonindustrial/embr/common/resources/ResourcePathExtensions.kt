package com.mussonindustrial.embr.common.resources

import com.inductiveautomation.ignition.common.resourcecollection.ResourcePath

val ResourcePath.pathString: String
    get() = path.toString()
