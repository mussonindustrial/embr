package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.JsonElement

data class EventReference(val name: String, val description: String?, val schema: JsonElement?)
