@file:Suppress("DEPRECATION")

package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.inductiveautomation.ignition.gateway.config.migration.ExtensionPointRecordMigrationStrategy
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceExtensionPoint
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceSettingsRecord
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpCommunityAgentConfig
import com.mussonindustrial.embr.snmp.agents.configuration.records.SnmpAgentV1DeviceRecord
import com.mussonindustrial.embr.snmp.agents.transport.SnmpCommunitySecurity
import org.snmp4j.mp.SnmpConstants

object SnmpAgentV1 {

    private const val TYPE_ID = "embr-snmp-agent-v1"

    val extensionPoint =
        SnmpAgentExtensionPoint(
            TYPE_ID,
            "Snmp.device.SnmpAgentV1.DisplayName",
            "Snmp.device.SnmpAgentV1.Description",
            SnmpCommunityAgentConfig::class.java,
            SnmpCommunitySecurity(SnmpConstants.version1),
        )

    val recordMigrationStrategy: ExtensionPointRecordMigrationStrategy =
        ExtensionPointRecordMigrationStrategy.newBuilder(TYPE_ID)
            .resourceType(DeviceExtensionPoint.DEVICE_RESOURCE_TYPE)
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
}
