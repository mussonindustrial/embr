package com.mussonindustrial.embr.snmp.agents.configuration.extensions

import com.codahale.metrics.health.HealthCheck
import com.inductiveautomation.ignition.gateway.config.ExtensionPoint
import com.inductiveautomation.ignition.gateway.config.ValidationErrors
import com.inductiveautomation.ignition.gateway.dataroutes.openapi.SchemaUtil
import com.inductiveautomation.ignition.gateway.opcua.server.api.Device
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceExtensionPoint
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceProfileConfig
import com.inductiveautomation.ignition.gateway.web.nav.ExtensionPointResourceForm
import com.inductiveautomation.ignition.gateway.web.nav.WebUiComponent
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDeviceImpl
import java.util.Optional

abstract class SnmpAgentExtensionPoint<C : SnmpAgentConfig>(
    typeId: String,
    nameKey: String,
    descriptionKey: String,
    private val settingsType: Class<C>,
) : DeviceExtensionPoint<C>(typeId, nameKey, descriptionKey, settingsType) {

    protected abstract fun createContext(
        context: DeviceContext,
        deviceConfig: DeviceProfileConfig,
        snmpConfig: C,
    ): SnmpAgentContext<C>

    protected open fun validateSecurity(settings: C, errors: ValidationErrors.Builder) {}

    override fun createDevice(
        context: DeviceContext,
        deviceConfig: DeviceProfileConfig,
        snmpConfig: C,
    ): Device = SnmpAgentDeviceImpl(createContext(context, deviceConfig, snmpConfig))

    override fun validate(settings: C?, errors: ValidationErrors.Builder) {
        if (settings == null) return
        settings.connectivity.validate(errors)
        validateSecurity(settings, errors)
        settings.healthcheck.validate(errors)
    }

    override fun getWebUiComponent(type: ExtensionPoint.ComponentType): Optional<WebUiComponent> =
        Optional.of(
            ExtensionPointResourceForm(
                DEVICE_RESOURCE_TYPE,
                "Device Connection",
                typeId,
                SchemaUtil.fromType(DeviceProfileConfig::class.java),
                SchemaUtil.fromType(settingsType),
                mutableSetOf<String>(),
            ),
        )

    override fun healthCheck(device: Device, deviceName: String): HealthCheck.Result {
        val status =
            (device as? SnmpAgentDevice)?.status
                ?: return HealthCheck.Result.unhealthy(device.status)
        return if (status.isHealthy) HealthCheck.Result.healthy(status.toString())
        else HealthCheck.Result.unhealthy(status.toString())
    }
}
