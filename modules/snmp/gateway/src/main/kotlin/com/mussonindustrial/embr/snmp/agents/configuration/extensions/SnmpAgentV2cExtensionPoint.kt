@file:Suppress("DEPRECATION")

package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.inductiveautomation.ignition.gateway.config.ValidationErrors
import com.inductiveautomation.ignition.gateway.config.migration.ExtensionPointRecordMigrationStrategy
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceProfileConfig
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceSettingsRecord
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityAgentConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpConnectivityConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpHealthcheckConfig
import com.mussonindustrial.embr.snmp.agents.configuration.records.SnmpAgentV2cDeviceRecord
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentCommunityContext
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import java.util.*
import org.snmp4j.mp.SnmpConstants

object SnmpAgentV2cExtensionPoint :
    SnmpAgentExtensionPoint<SnmpAgentV2cExtensionPoint.Config>(
        "embr-snmp-agent-v2c",
        "Snmp.device.SnmpAgentV2c.DisplayName",
        "Snmp.device.SnmpAgentV2c.Description",
        Config::class.java,
    ) {

    val recordMigrationStrategy: ExtensionPointRecordMigrationStrategy =
        ExtensionPointRecordMigrationStrategy.newBuilder(typeId)
            .resourceType(DEVICE_RESOURCE_TYPE)
            .profileMeta(DeviceSettingsRecord.META)
            .settingsRecordForeignKey(SnmpAgentV2cDeviceRecord.DEVICE_SETTINGS)
            .settingsMeta(SnmpAgentV2cDeviceRecord.META)
            .settingsEncoder { builder ->
                SnmpAgentV2cDeviceRecord.apply {
                    builder.withCustomFieldName(ADDRESS, "connectivity.address")
                    builder.withCustomFieldName(TIMEOUT, "connectivity.timeout")
                    builder.withCustomFieldName(HEALTHCHECK_FREQUENCY, "healthcheck.frequency")
                    builder.withCustomFieldName(HEALTHCHECK_OID, "healthcheck.oid")
                    builder.withCustomFieldName(COMMUNITY_READ, "community.read")
                    builder.withCustomFieldName(COMMUNITY_WRITE, "community.write")
                }
            }
            .build()

    override fun createContext(
        context: DeviceContext,
        deviceConfig: DeviceProfileConfig,
        snmpConfig: Config,
    ): SnmpAgentContext<Config> =
        SnmpAgentCommunityContext(context, deviceConfig, snmpConfig, SnmpConstants.version2c)

    override fun validateSecurity(settings: Config, errors: ValidationErrors.Builder) {
        settings.community.validate(errors)
    }

    class Config(
        override val connectivity: SnmpConnectivityConfig,
        override val community: SnmpCommunityConfig,
        override val healthcheck: SnmpHealthcheckConfig,
    ) : SnmpCommunityAgentConfig
}
