@file:Suppress("DEPRECATION")

package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.inductiveautomation.ignition.gateway.config.migration.ExtensionPointRecordMigrationStrategy
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceExtensionPoint
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceSettingsRecord
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityAgentConfig
import com.mussonindustrial.embr.snmp.agents.configuration.records.SnmpAgentV2cDeviceRecord
import com.mussonindustrial.embr.snmp.agents.transport.SnmpCommunitySecurity
import org.snmp4j.mp.SnmpConstants

object SnmpAgentV2c {

    private const val TYPE_ID = "embr-snmp-agent-v2c"

    val extensionPoint =
        SnmpAgentExtensionPoint(
            TYPE_ID,
            "Snmp.device.SnmpAgentV2c.DisplayName",
            "Snmp.device.SnmpAgentV2c.Description",
            SnmpCommunityAgentConfig::class.java,
            SnmpCommunitySecurity(SnmpConstants.version2c),
        )

    val recordMigrationStrategy: ExtensionPointRecordMigrationStrategy =
        ExtensionPointRecordMigrationStrategy.newBuilder(TYPE_ID)
            .resourceType(DeviceExtensionPoint.DEVICE_RESOURCE_TYPE)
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
}
