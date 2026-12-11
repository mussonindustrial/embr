package com.mussonindustrial.embr.snmp.agents.devices

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.SnmpGatewayContext
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import com.mussonindustrial.embr.snmp.agents.discovery.OidDiscovery
import com.mussonindustrial.embr.snmp.agents.objects.BoundedObjectModel
import com.mussonindustrial.embr.snmp.agents.opc.DeviceAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.browse.OidAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.browse.OidTreeRootAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.diagnostics.DiagnosticAddressSpace
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import com.mussonindustrial.embr.snmp.mibs.MibIndex
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.WellKnownOids
import java.time.Clock
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.LifecycleManager

class SnmpAgentDeviceImpl<T : SnmpAgentConfig>(override val context: SnmpAgentContext<T>) :
    AddressSpaceComposite(context.deviceContext.server), SnmpAgentDevice {

    val lifecycleManager = LifecycleManager(LifecycleManager.ShutdownOrder.INVERSE)

    val logger: LoggerEx = context.logger.createSubLogger(this::class.java)

    @Volatile private var hasFaulted = false

    override val status: SnmpAgentDevice.Status
        get() =
            if (hasFaulted) SnmpAgentDevice.Status.FAULTED
            else SnmpAgentDevice.Status.of(client.connection.state)

    override val client = createClient()
    override val discovery = OidDiscovery(client, Clock.systemUTC())

    override val mibs: MibIndex
        get() = SnmpGatewayContext.instance.mibs.index

    private val healthcheck = SnmpAgentHealthcheck(this)
    private val deviceAddressSpace = DeviceAddressSpace(this, this)
    private val diagnosticAddressSpace = DiagnosticAddressSpace(this, this)
    private val oidTreeRootAddressSpace = OidTreeRootAddressSpace(this, this)
    private val oidAddressSpace = OidAddressSpace(this, this)

    init {
        lifecycleManager.addStartupTask { SnmpGatewayContext.instance.initOpcUaServer(server) }
        lifecycleManager.addLifecycle(context)
        lifecycleManager.addLifecycle(client)
        lifecycleManager.addLifecycle(deviceAddressSpace)
        lifecycleManager.addLifecycle(diagnosticAddressSpace)
        lifecycleManager.addLifecycle(oidTreeRootAddressSpace)
        lifecycleManager.addLifecycle(oidAddressSpace)
        lifecycleManager.addLifecycle(healthcheck)
        lifecycleManager.addStartupTask { restoreSubscriptions() }
        lifecycleManager.addLifecycle(discovery)
    }

    override fun getStatus(): String = status.toString()

    override fun startup() {
        logger.debug("Starting up...")
        try {
            lifecycleManager.startup()
            SnmpGatewayContext.instance.agentRegistry.register(this)
        } catch (e: Throwable) {
            hasFaulted = true
            logger.error("Failed to start device [${context.deviceContext.name}]", e)
        }
    }

    override fun shutdown() {
        logger.debug("Shutting down...")
        try {
            lifecycleManager.shutdown()
            SnmpGatewayContext.instance.agentRegistry.unregister(this)
        } catch (e: Throwable) {
            logger.error("Failed to shutdown device [${context.deviceContext.name}]", e)
        }
    }

    private fun createClient(): SnmpAgentClient {
        val scheduler =
            SnmpAgentRequestScheduler(
                context,
                server.scheduledExecutorService,
                Clock.systemUTC(),
                logger,
                reconnectProbe = reconnectProbe(),
            )
        return SnmpAgentClient(context, scheduler, SnmpAgentProfile(), BoundedObjectModel(), logger)
    }

    private fun reconnectProbe(): Oid =
        context.snmpConfig.healthcheck.oid?.takeIf { it.isNotBlank() }?.let { Oid.parse(it) }
            ?: WellKnownOids.SYS_OBJECT_ID

    private fun restoreSubscriptions() {
        context.deviceContext.gatewayContext.executionManager.executeOnce {
            onDataItemsCreated(
                context.deviceContext.subscriptionModel.getDataItems(context.deviceContext.name),
            )
        }
    }
}
