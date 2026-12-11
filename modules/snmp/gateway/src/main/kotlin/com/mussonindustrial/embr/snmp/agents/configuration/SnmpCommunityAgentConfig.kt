package com.mussonindustrial.embr.snmp.agents.configuration

class SnmpCommunityAgentConfig(
    override val connectivity: SnmpConnectivityConfig,
    val community: SnmpCommunityConfig,
    override val healthcheck: SnmpHealthcheckConfig,
) : SnmpAgentConfig
