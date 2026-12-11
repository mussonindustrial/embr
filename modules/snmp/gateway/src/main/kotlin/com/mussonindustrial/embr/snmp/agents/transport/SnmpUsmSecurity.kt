package com.mussonindustrial.embr.snmp.agents.transport

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.inductiveautomation.ignition.gateway.secrets.SecretConfig
import com.mussonindustrial.embr.gateway.secrets.getAsString
import com.mussonindustrial.embr.snmp.agents.configuration.extensions.SnmpAgentV3
import com.mussonindustrial.embr.snmp.protocols.AuthenticationProtocol
import com.mussonindustrial.embr.snmp.protocols.PrivacyProtocol
import org.snmp4j.DirectUserTarget
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.OctetString

object SnmpUsmSecurity : SnmpAgentSecurity<SnmpAgentV3.Config> {

    override fun readTarget(
        config: SnmpAgentV3.Config,
        address: Address,
        context: DeviceContext,
    ): Target<Address> = userTarget(config, address, context)

    override fun writeTarget(
        config: SnmpAgentV3.Config,
        address: Address,
        context: DeviceContext,
    ): Target<Address> = userTarget(config, address, context)

    private fun userTarget(
        config: SnmpAgentV3.Config,
        address: Address,
        context: DeviceContext,
    ): Target<Address> {
        val authentication = config.authentication
        val privacy = config.privacy
        return DirectUserTarget(
            address,
            OctetString(authentication.username),
            authentication.protocol.mappedProtocol,
            authentication.password
                .takeIf { authentication.protocol != AuthenticationProtocol.None }
                .resolvedIn(context),
            privacy.protocol.mappedProtocol,
            privacy.password
                .takeIf { privacy.protocol != PrivacyProtocol.None }
                .resolvedIn(context),
        )
    }

    private fun SecretConfig?.resolvedIn(context: DeviceContext): OctetString? =
        this?.let { OctetString(context.gatewayContext.getAsString(it)) }
}
