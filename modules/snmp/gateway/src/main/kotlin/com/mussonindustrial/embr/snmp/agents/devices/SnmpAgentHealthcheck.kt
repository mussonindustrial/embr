package com.mussonindustrial.embr.snmp.agents.devices

import com.mussonindustrial.embr.snmp.SnmpGatewayContext
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.model.Oid
import java.util.concurrent.TimeUnit
import org.eclipse.milo.opcua.sdk.server.Lifecycle

class SnmpAgentHealthcheck(private val device: SnmpAgentDeviceImpl<*>) : Lifecycle {

    private val config = device.context.snmpConfig.healthcheck
    private val logger = device.logger.createSubLogger(SnmpAgentHealthcheck::class.java)
    private val taskName = device.context.deviceContext.name

    override fun startup() {
        val frequency = config.frequency?.takeIf { it > 0 }
        if (frequency == null || config.oid.isNullOrEmpty()) {
            logger.debug("Health check disabled, skipping scheduling...")
            return
        }

        logger.debug("Starting health check...")
        SnmpGatewayContext.instance.snmpExecutionManager.registerAtFixedRateWithInitialDelay(
            TASK_OWNER,
            taskName,
            ::check,
            frequency,
            TimeUnit.MILLISECONDS,
            INITIAL_DELAY_MILLIS,
        )
    }

    override fun shutdown() {
        SnmpGatewayContext.instance.snmpExecutionManager.unRegister(TASK_OWNER, taskName)
    }

    private fun check() {
        device.client.read(listOf(Oid.parse(config.oid!!)), RequestUrgency.BACKGROUND).thenAccept {
            logger.trace("Health check result: ${it.first().value.statusCode}")
        }
    }

    private companion object {
        const val TASK_OWNER = "healthcheck"
        const val INITIAL_DELAY_MILLIS = 1000
    }
}
