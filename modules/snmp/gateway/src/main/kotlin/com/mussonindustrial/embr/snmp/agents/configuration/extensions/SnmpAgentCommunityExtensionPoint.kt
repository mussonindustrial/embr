package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.inductiveautomation.ignition.gateway.config.ValidationErrors
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceProfileConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityAgentConfig
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentCommunityContext
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext

abstract class SnmpAgentCommunityExtensionPoint<C : SnmpCommunityAgentConfig>(
    typeId: String,
    nameKey: String,
    descriptionKey: String,
    settingsType: Class<C>,
    private val snmpVersion: Int,
) : SnmpAgentExtensionPoint<C>(typeId, nameKey, descriptionKey, settingsType) {

    override fun createContext(
        context: DeviceContext,
        deviceConfig: DeviceProfileConfig,
        snmpConfig: C,
    ): SnmpAgentContext<C> =
        SnmpAgentCommunityContext(context, deviceConfig, snmpConfig, snmpVersion)

    override fun validateSecurity(settings: C, errors: ValidationErrors.Builder) {
        settings.community.validate(errors)
    }
}
