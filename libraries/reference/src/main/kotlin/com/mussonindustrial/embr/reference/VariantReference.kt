package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.JsonElement

data class VariantReference(
    val id: String,
    val label: String,
    val tooltip: String?,
    val props: JsonElement?,
)
