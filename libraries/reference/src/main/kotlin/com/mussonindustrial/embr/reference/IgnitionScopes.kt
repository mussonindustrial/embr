package com.mussonindustrial.embr.reference

import com.mussonindustrial.embr.common.IgnitionScope

val IgnitionScope.label: String
    get() = this.name.lowercase()
