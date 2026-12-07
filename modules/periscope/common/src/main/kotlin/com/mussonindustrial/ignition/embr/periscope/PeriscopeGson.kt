package com.mussonindustrial.ignition.embr.periscope

import com.inductiveautomation.ignition.common.gson.Gson
import com.inductiveautomation.ignition.common.gson.GsonBuilder
import com.mussonindustrial.ignition.embr.periscope.resources.compiler.DiagnosticSeverity
import com.mussonindustrial.ignition.embr.periscope.resources.compiler.DiagnosticSeverityAdapter

val PeriscopeGson: Gson =
    GsonBuilder()
        .registerTypeAdapter(DiagnosticSeverity::class.java, DiagnosticSeverityAdapter())
        .serializeNulls()
        .setPrettyPrinting()
        .create()
