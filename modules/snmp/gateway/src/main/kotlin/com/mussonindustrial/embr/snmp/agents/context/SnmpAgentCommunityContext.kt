package com.mussonindustrial.embr.snmp.agents.context

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceProfileConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityAgentConfig
import org.snmp4j.CommunityTarget
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.OctetString

class SnmpAgentCommunityContext(
    deviceContext: DeviceContext,
    deviceConfig: DeviceProfileConfig,
    snmpConfig: SnmpCommunityAgentConfig,
    private val snmpVersion: Int,
) : SnmpAgentContext<SnmpCommunityAgentConfig>(deviceContext, deviceConfig, snmpConfig) {

    override fun createReadTarget(address: Address): Target<Address> =
        communityTarget(address, snmpConfig.community.read)

    override fun createWriteTarget(address: Address): Target<Address>? =
        snmpConfig.community.write?.let { communityTarget(address, it) }

    private fun communityTarget(address: Address, community: String): Target<Address> =
        CommunityTarget(address, OctetString(community)).apply {
            version = snmpVersion
            timeout = timeoutMillis
        }
}
