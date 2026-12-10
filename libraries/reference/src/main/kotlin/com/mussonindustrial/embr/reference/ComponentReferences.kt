package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.JsonElement
import com.inductiveautomation.ignition.common.gson.JsonParser
import com.inductiveautomation.ignition.common.jsonschema.JsonSchema
import com.inductiveautomation.perspective.common.api.ComponentDescriptor
import com.inductiveautomation.perspective.common.api.ComponentEventDescriptor
import com.inductiveautomation.perspective.common.api.PaletteEntry
import com.mussonindustrial.embr.common.reflect.getSuperPrivateProperty
import com.mussonindustrial.embr.perspective.common.component.PerspectiveComponent

fun findComponentReferences(
    classNames: List<String>,
    loader: ClassLoader,
): List<ComponentReference> =
    classNames
        .mapNotNull { perspectiveComponentOf(it, loader) }
        .map { toComponentReference(it, loader) }
        .sortedBy { it.id }

private fun perspectiveComponentOf(className: String, loader: ClassLoader): PerspectiveComponent? {
    if (!className.endsWith("\$Companion")) return null
    val companionClass = Class.forName(className, false, loader)
    if (!PerspectiveComponent::class.java.isAssignableFrom(companionClass)) return null
    val ownerClass = Class.forName(className.removeSuffix("\$Companion"), true, loader)
    return ownerClass.getField("Companion").get(null) as PerspectiveComponent
}

private fun toComponentReference(
    component: PerspectiveComponent,
    loader: ClassLoader,
): ComponentReference {
    val descriptor: ComponentDescriptor = component.descriptor
    return ComponentReference(
        id = descriptor.id(),
        name = descriptor.name(),
        paletteCategory = descriptor.paletteCategory(),
        deprecated = descriptor.deprecated(),
        props = readJsonResource(loader, "schemas/components/${descriptor.id()}/props.json"),
        events = descriptor.events().map(::toEventReference),
        variants = descriptor.paletteEntries().map(::toVariantReference),
    )
}

private fun toEventReference(event: ComponentEventDescriptor) =
    EventReference(
        name = event.name,
        description = event.description,
        schema = event.schema?.let(::schemaJson),
    )

private fun toVariantReference(entry: PaletteEntry) =
    VariantReference(
        id = entry.variantId,
        label = entry.label,
        tooltip = entry.tooltip,
        props = entry.initialProps,
    )

private fun schemaJson(schema: JsonSchema): JsonElement =
    schema.getSuperPrivateProperty("schemaNode") as JsonElement

private fun readJsonResource(loader: ClassLoader, path: String): JsonElement? =
    loader.getResourceAsStream(path)?.reader()?.use(JsonParser::parseReader)
