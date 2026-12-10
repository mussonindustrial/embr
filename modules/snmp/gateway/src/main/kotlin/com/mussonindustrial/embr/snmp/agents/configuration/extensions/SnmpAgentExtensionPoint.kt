package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.codahale.metrics.health.HealthCheck
import com.inductiveautomation.ignition.gateway.opcua.server.api.Device
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceExtensionPoint
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice

abstract class SnmpAgentExtensionPoint<C : SnmpAgentConfig>(
    typeId: String,
    nameKey: String,
    descriptionKey: String,
    settingsType: Class<C>,
) : DeviceExtensionPoint<C>(typeId, nameKey, descriptionKey, settingsType) {

    override fun healthCheck(device: Device, deviceName: String): HealthCheck.Result {
        val status =
            (device as? SnmpAgentDevice)?.status
                ?: return HealthCheck.Result.unhealthy(device.status)
        return if (status.isHealthy) HealthCheck.Result.healthy(status.toString())
        else HealthCheck.Result.unhealthy(status.toString())
    }
}
