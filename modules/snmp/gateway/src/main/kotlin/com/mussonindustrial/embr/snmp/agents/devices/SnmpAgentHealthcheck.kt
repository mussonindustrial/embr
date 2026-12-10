package com.mussonindustrial.embr.snmp.agents.devices

import com.mussonindustrial.embr.snmp.SnmpGatewayContext
import com.mussonindustrial.embr.snmp.model.Snmp4jOid
import java.util.concurrent.TimeUnit
import org.eclipse.milo.opcua.sdk.server.Lifecycle

class SnmpAgentHealthcheck(private val device: SnmpAgentDeviceImpl<*>) : Lifecycle {

    private val config = device.context.snmpConfig.healthcheck
    private val logger = device.logger.createSubLogger(SnmpAgentHealthcheck::class.java)
    private val taskName = device.context.deviceContext.name

    private val isEnabled: Boolean
        get() = (config.frequency ?: 0) > 0 && !config.oid.isNullOrEmpty()

    override fun startup() {
        if (!isEnabled) {
            logger.debug("Health check disabled, skipping scheduling...")
            device.recordHealth(SnmpAgentDevice.Status.UNKNOWN)
            return
        }

        logger.debug("Starting health check...")
        SnmpGatewayContext.instance.snmpExecutionManager.registerAtFixedRateWithInitialDelay(
            TASK_OWNER,
            taskName,
            ::check,
            config.frequency ?: DEFAULT_FREQUENCY_MILLIS,
            TimeUnit.MILLISECONDS,
            INITIAL_DELAY_MILLIS,
        )
    }

    override fun shutdown() {
        SnmpGatewayContext.instance.snmpExecutionManager.unRegister(TASK_OWNER, taskName)
    }

    private fun check() {
        if (!isEnabled) {
            device.recordHealth(SnmpAgentDevice.Status.UNKNOWN)
            return
        }

        val response = device.read(listOf(Snmp4jOid(config.oid!!))).first()
        val isGood = response.value.statusCode.isGood
        logger.trace("Health check result: $isGood")
        device.recordHealth(
            if (isGood) SnmpAgentDevice.Status.CONNECTED else SnmpAgentDevice.Status.DISCONNECTED,
        )
    }

    private companion object {
        const val TASK_OWNER = "healthcheck"
        const val DEFAULT_FREQUENCY_MILLIS = 10_000
        const val INITIAL_DELAY_MILLIS = 1000
    }
}
