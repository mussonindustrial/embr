@file:Suppress("DEPRECATION")

package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.inductiveautomation.ignition.gateway.config.ValidationErrors
import com.inductiveautomation.ignition.gateway.config.migration.ExtensionPointRecordMigrationStrategy
import com.inductiveautomation.ignition.gateway.opcua.server.api.*
import com.inductiveautomation.ignition.gateway.web.nav.*
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityAgentConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpConnectivityConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpHealthcheckConfig
import com.mussonindustrial.embr.snmp.agents.configuration.records.SnmpAgentV1DeviceRecord
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentCommunityContext
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import java.util.*
import org.snmp4j.mp.SnmpConstants

object SnmpAgentV1ExtensionPoint :
    SnmpAgentExtensionPoint<SnmpAgentV1ExtensionPoint.Config>(
        "embr-snmp-agent-v1",
        "Snmp.device.SnmpAgentV1.DisplayName",
        "Snmp.device.SnmpAgentV1.Description",
        Config::class.java,
    ) {

    val recordMigrationStrategy: ExtensionPointRecordMigrationStrategy =
        ExtensionPointRecordMigrationStrategy.newBuilder(typeId)
            .resourceType(DEVICE_RESOURCE_TYPE)
            .profileMeta(DeviceSettingsRecord.META)
            .settingsRecordForeignKey(SnmpAgentV1DeviceRecord.DEVICE_SETTINGS)
            .settingsMeta(SnmpAgentV1DeviceRecord.META)
            .settingsEncoder { builder ->
                SnmpAgentV1DeviceRecord.apply {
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
        SnmpAgentCommunityContext(context, deviceConfig, snmpConfig, SnmpConstants.version1)

    override fun validateSecurity(settings: Config, errors: ValidationErrors.Builder) {
        settings.community.validate(errors)
    }

    class Config(
        override val connectivity: SnmpConnectivityConfig,
        override val community: SnmpCommunityConfig,
        override val healthcheck: SnmpHealthcheckConfig,
    ) : SnmpCommunityAgentConfig
}
