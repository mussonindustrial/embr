@file:Suppress("DEPRECATION")

package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.inductiveautomation.ignition.gateway.config.migration.ExtensionPointRecordMigrationStrategy
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceExtensionPoint
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceSettingsRecord
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpConnectivityConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpHealthcheckConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpV3AuthenticationConfig
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpV3PrivacyConfig
import com.mussonindustrial.embr.snmp.agents.configuration.records.SnmpAgentV3DeviceRecord
import com.mussonindustrial.embr.snmp.agents.transport.SnmpUsmSecurity

object SnmpAgentV3 {

    private const val TYPE_ID = "embr-snmp-agent-v3"

    val extensionPoint =
        SnmpAgentExtensionPoint(
            TYPE_ID,
            "Snmp.device.SnmpAgentV3.DisplayName",
            "Snmp.device.SnmpAgentV3.Description",
            Config::class.java,
            SnmpUsmSecurity,
        )

    val recordMigrationStrategy: ExtensionPointRecordMigrationStrategy =
        ExtensionPointRecordMigrationStrategy.newBuilder(TYPE_ID)
            .resourceType(DeviceExtensionPoint.DEVICE_RESOURCE_TYPE)
            .profileMeta(DeviceSettingsRecord.META)
            .settingsRecordForeignKey(SnmpAgentV3DeviceRecord.DEVICE_SETTINGS)
            .settingsMeta(SnmpAgentV3DeviceRecord.META)
            .settingsEncoder { builder ->
                SnmpAgentV3DeviceRecord.apply {
                    builder.withCustomFieldName(ADDRESS, "connectivity.address")
                    builder.withCustomFieldName(TIMEOUT, "connectivity.timeout")
                    builder.withCustomFieldName(HEALTHCHECK_FREQUENCY, "healthcheck.frequency")
                    builder.withCustomFieldName(HEALTHCHECK_OID, "healthcheck.oid")
                    builder.withCustomFieldName(AUTH_USERNAME, "authentication.username")
                    builder.withCustomFieldName(AUTH_PROTOCOL, "authentication.protocol")
                    builder.withCustomFieldName(AUTH_PASSWORD, "authentication.password")
                    builder.withCustomFieldName(PRIVACY_PROTOCOL, "privacy.protocol")
                    builder.withCustomFieldName(PRIVACY_PASSWORD, "privacy.password")
                }
            }
            .build()

    class Config(
        override val connectivity: SnmpConnectivityConfig,
        val authentication: SnmpV3AuthenticationConfig,
        val privacy: SnmpV3PrivacyConfig,
        override val healthcheck: SnmpHealthcheckConfig,
    ) : SnmpAgentConfig
}
