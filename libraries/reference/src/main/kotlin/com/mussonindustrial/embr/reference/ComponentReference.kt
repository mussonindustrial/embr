package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.JsonElement

data class ComponentReference(
    val id: String,
    val name: String,
    val paletteCategory: String?,
    val deprecated: Boolean,
    val props: JsonElement?,
    val events: List<EventReference>,
    val variants: List<VariantReference>,
)
