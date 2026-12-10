package com.mussonindustrial.embr.snmp.agents.configuration

interface SnmpCommunityAgentConfig : SnmpAgentConfig {
    val community: SnmpCommunityConfig
}
