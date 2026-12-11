package com.mussonindustrial.embr.snmp.agents.transport

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceProfileConfig
import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.sendAsync
import java.util.concurrent.CompletableFuture
import org.eclipse.milo.opcua.sdk.server.Lifecycle
import org.snmp4j.PDU
import org.snmp4j.Snmp
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.GenericAddress
import org.snmp4j.transport.DefaultTcpTransportMapping
import org.snmp4j.transport.DefaultUdpTransportMapping
import org.snmp4j.util.DefaultPDUFactory
import org.snmp4j.util.PDUFactory

class SnmpAgentContext<C : SnmpAgentConfig>(
    val deviceContext: DeviceContext,
    val deviceConfig: DeviceProfileConfig,
    val snmpConfig: C,
    private val security: SnmpAgentSecurity<C>,
) : Lifecycle, SnmpAgentSession {

    val logger: LoggerEx =
        getLoggerEx(
            mapOf(
                "device-name" to deviceContext.name,
                "device-type" to deviceConfig.type,
                "address" to snmpConfig.connectivity.address,
            ),
        )

    private val pduFactory: PDUFactory = DefaultPDUFactory()
    val snmp =
        Snmp(DefaultUdpTransportMapping()).apply {
            addTransportMapping(DefaultTcpTransportMapping())
        }

    override lateinit var readTarget: Target<Address>
        private set

    override var writeTarget: Target<Address>? = null
        private set

    private val timeoutMillis: Long
        get() = snmpConfig.connectivity.timeout.toLong()

    override fun startup() {
        val address = agentAddress()
        readTarget =
            security.readTarget(snmpConfig, address, deviceContext).apply {
                timeout = timeoutMillis
            }
        writeTarget =
            security.writeTarget(snmpConfig, address, deviceContext)?.apply {
                timeout = timeoutMillis
            }
        snmp.listen()
    }

    override fun shutdown() {
        snmp.close()
    }

    override fun createPdu(target: Target<Address>, type: Int): PDU =
        pduFactory.createPDU(target).apply { this.type = type }

    override fun send(request: PDU, target: Target<Address>): CompletableFuture<PDU?> =
        try {
            snmp.sendAsync(request, target)
        } catch (e: Exception) {
            logger.debug("Sending ${PDU.getTypeString(request.type)} failed: ${e.message}", e)
            completed(null)
        }

    private fun agentAddress(): Address =
        GenericAddress.parse(snmpConfig.connectivity.address)
            ?: throw IllegalArgumentException(
                "Failed to parse address ${snmpConfig.connectivity.address}.",
            )
}
