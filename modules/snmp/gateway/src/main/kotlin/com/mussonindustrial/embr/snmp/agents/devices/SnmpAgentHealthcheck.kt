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
        if (!isEnabled) return
        val response = device.client.read(listOf(Snmp4jOid(config.oid!!))).join().first()
        logger.trace("Health check result: ${response.value.statusCode}")
    }

    private companion object {
        const val TASK_OWNER = "healthcheck"
        const val DEFAULT_FREQUENCY_MILLIS = 10_000
        const val INITIAL_DELAY_MILLIS = 1000
    }
}
