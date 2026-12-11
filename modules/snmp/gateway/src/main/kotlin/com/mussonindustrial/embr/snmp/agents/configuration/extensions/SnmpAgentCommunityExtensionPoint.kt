package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.inductiveautomation.ignition.gateway.config.ValidationErrors
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceProfileConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityAgentConfig
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentCommunityContext
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext

abstract class SnmpAgentCommunityExtensionPoint(
    typeId: String,
    nameKey: String,
    descriptionKey: String,
    private val snmpVersion: Int,
) :
    SnmpAgentExtensionPoint<SnmpCommunityAgentConfig>(
        typeId,
        nameKey,
        descriptionKey,
        SnmpCommunityAgentConfig::class.java,
    ) {

    override fun createContext(
        context: DeviceContext,
        deviceConfig: DeviceProfileConfig,
        snmpConfig: SnmpCommunityAgentConfig,
    ): SnmpAgentContext<SnmpCommunityAgentConfig> =
        SnmpAgentCommunityContext(context, deviceConfig, snmpConfig, snmpVersion)

    override fun validateSecurity(
        settings: SnmpCommunityAgentConfig,
        errors: ValidationErrors.Builder,
    ) {
        settings.community.validate(errors)
    }
}
