package com.mussonindustrial.embr.snmp.agents.transport

import com.inductiveautomation.ignition.gateway.config.ValidationErrors
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityAgentConfig
import org.snmp4j.CommunityTarget
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.OctetString

class SnmpCommunitySecurity(private val version: Int) :
    SnmpAgentSecurity<SnmpCommunityAgentConfig> {

    override fun validate(config: SnmpCommunityAgentConfig, errors: ValidationErrors.Builder) {
        config.community.validate(errors)
    }

    override fun readTarget(
        config: SnmpCommunityAgentConfig,
        address: Address,
        context: DeviceContext,
    ): Target<Address> = communityTarget(address, config.community.read)

    override fun writeTarget(
        config: SnmpCommunityAgentConfig,
        address: Address,
        context: DeviceContext,
    ): Target<Address>? = config.community.write?.let { communityTarget(address, it) }

    private fun communityTarget(address: Address, community: String): Target<Address> =
        CommunityTarget(address, OctetString(community)).apply {
            version = this@SnmpCommunitySecurity.version
        }
}
