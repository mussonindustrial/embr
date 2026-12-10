package com.mussonindustrial.embr.common.scripting

enum class ScriptScope {
    GATEWAY,
    CLIENT,
    DESIGNER;

    companion object {
        val ALL = entries.toSet()
    }
}
