package com.mussonindustrial.embr.snmp.agents.events

data class SnmpAgentAdaptation(
    val key: SnmpAgentStateKey,
    val from: Any?,
    val to: Any?,
    val because: String,
    val subject: Any? = null,
) {
    val description: String
        get() {
            val about = subject?.let { " $it" }.orEmpty()
            return "${key.displayName}$about: $from → $to because $because"
        }
}
