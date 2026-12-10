package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.JsonElement

const val REFERENCE_FORMAT_VERSION = 1

data class ModuleReference(
    val formatVersion: Int,
    val module: ModuleInfo,
    val components: List<ComponentReference>,
)

data class ModuleInfo(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val requiredIgnitionVersion: String,
)

data class ComponentReference(
    val id: String,
    val name: String,
    val paletteCategory: String?,
    val deprecated: Boolean,
    val props: JsonElement?,
    val events: List<EventReference>,
    val variants: List<VariantReference>,
)

data class EventReference(
    val name: String,
    val description: String?,
    val schema: JsonElement?,
)

data class VariantReference(
    val id: String,
    val label: String,
    val tooltip: String?,
    val props: JsonElement?,
)
