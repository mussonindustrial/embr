package com.mussonindustrial.ignition.embr.periscope.component

import com.mussonindustrial.ignition.embr.periscope.resources.ComponentAttributes
import com.mussonindustrial.ignition.embr.periscope.resources.language.ComponentDefinition
import javax.swing.Icon

data class ComponentInfo(
    val attributes: ComponentAttributes,
    val definition: ComponentDefinition,
    val icon: Icon,
    val diagnostics: List<String>,
    val ownsId: Boolean,
) {
    val id: String
        get() = attributes.id

    val path: String
        get() = definition.path

    val name: String
        get() = attributes.name.ifBlank { path.substringAfterLast('/') }
}
