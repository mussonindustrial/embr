package com.mussonindustrial.embr.snmp.agents.context

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceProfileConfig
import com.inductiveautomation.ignition.gateway.secrets.SecretConfig
import com.mussonindustrial.embr.gateway.secrets.getAsString
import com.mussonindustrial.embr.snmp.agents.configuration.extensions.SnmpAgentV3ExtensionPoint
import com.mussonindustrial.embr.snmp.protocols.AuthenticationProtocol
import com.mussonindustrial.embr.snmp.protocols.PrivacyProtocol
import org.snmp4j.DirectUserTarget
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.OctetString

class SnmpAgentUserContext(
    deviceContext: DeviceContext,
    deviceConfig: DeviceProfileConfig,
    snmpConfig: SnmpAgentV3ExtensionPoint.Config,
) : SnmpAgentContext<SnmpAgentV3ExtensionPoint.Config>(deviceContext, deviceConfig, snmpConfig) {

    override fun createReadTarget(address: Address): Target<Address> = userTarget(address)

    override fun createWriteTarget(address: Address): Target<Address> = userTarget(address)

    private fun userTarget(address: Address): Target<Address> {
        val authentication = snmpConfig.authentication
        val privacy = snmpConfig.privacy
        return DirectUserTarget(
                address,
                OctetString(authentication.username),
                authentication.protocol.mappedProtocol,
                authentication.password
                    .takeIf { authentication.protocol != AuthenticationProtocol.None }
                    .resolvedPassphrase(),
                privacy.protocol.mappedProtocol,
                privacy.password
                    .takeIf { privacy.protocol != PrivacyProtocol.None }
                    .resolvedPassphrase(),
            )
            .apply { timeout = timeoutMillis }
    }

    private fun SecretConfig?.resolvedPassphrase(): OctetString? =
        this?.let { OctetString(deviceContext.gatewayContext.getAsString(it)) }
}
