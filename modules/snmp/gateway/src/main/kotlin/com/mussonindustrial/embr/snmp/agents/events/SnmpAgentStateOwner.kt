package com.mussonindustrial.embr.snmp.agents.events

interface SnmpAgentStateOwner : SnmpAgentEventHandler {

    val owns: List<SnmpAgentState<*>>
}
