package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.JsonElement
import com.inductiveautomation.ignition.common.gson.JsonParser
import com.inductiveautomation.ignition.common.jsonschema.JsonSchema
import com.inductiveautomation.perspective.common.api.ComponentDescriptor
import com.inductiveautomation.perspective.common.api.ComponentEventDescriptor
import com.inductiveautomation.perspective.common.api.PaletteEntry
import com.mussonindustrial.embr.common.reflect.getSuperPrivateProperty
import com.mussonindustrial.embr.perspective.common.component.PerspectiveComponent

private const val COMPANION_SUFFIX = "\$Companion"

fun ClassLoader.findComponentReferences(classNames: List<String>): List<ComponentReference> {
    val components = classNames.mapNotNull { this.loadPerspectiveComponent(it) }
    return components.map { it.descriptor.toReference(this) }.sortedBy { it.id }
}

private fun ClassLoader.loadPerspectiveComponent(className: String): PerspectiveComponent? {
    if (!className.endsWith(COMPANION_SUFFIX)) {
        return null
    }

    val companionClass = Class.forName(className, false, this)
    if (!PerspectiveComponent::class.java.isAssignableFrom(companionClass)) {
        return null
    }

    val ownerClass = Class.forName(className.removeSuffix(COMPANION_SUFFIX), true, this)
    return ownerClass.getField("Companion").get(null) as PerspectiveComponent
}

private fun ComponentDescriptor.toReference(loader: ClassLoader): ComponentReference {
    return ComponentReference(
        id = this.id(),
        name = this.name(),
        paletteCategory = this.paletteCategory(),
        deprecated = this.deprecated(),
        props = loader.readJsonResource("schemas/components/${this.id()}/props.json"),
        events = this.events().map { it.toReference() },
        variants = this.paletteEntries().map { it.toReference() },
    )
}

private fun ComponentEventDescriptor.toReference(): EventReference {
    return EventReference(
        name = this.name,
        description = this.description,
        schema = this.schema?.schemaJson,
    )
}

private fun PaletteEntry.toReference(): VariantReference {
    return VariantReference(
        id = this.variantId,
        label = this.label,
        tooltip = this.tooltip,
        props = this.initialProps,
    )
}

private val JsonSchema.schemaJson: JsonElement
    get() {
        return this.getSuperPrivateProperty("schemaNode") as JsonElement
    }

private fun ClassLoader.readJsonResource(path: String): JsonElement? {
    val stream = this.getResourceAsStream(path) ?: return null
    return stream.reader().use { JsonParser.parseReader(it) }
}
