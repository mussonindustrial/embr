package com.mussonindustrial.embr.snmp.mibs

data class MibProblem(val source: String, val line: Int, val message: String) {
    override fun toString(): String = "$source:$line: $message"
}
