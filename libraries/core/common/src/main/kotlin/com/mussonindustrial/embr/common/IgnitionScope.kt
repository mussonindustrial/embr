package com.mussonindustrial.embr.common

enum class IgnitionScope {
    GATEWAY,
    CLIENT,
    DESIGNER;

    companion object {
        val ALL = entries.toSet()
    }
}
