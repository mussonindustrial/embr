package com.mussonindustrial.embr.snmp.agents.devices

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.SnmpGatewayContext
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClientImpl
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentDiagnostics
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentTuning
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import com.mussonindustrial.embr.snmp.agents.discovery.OidDiscovery
import com.mussonindustrial.embr.snmp.agents.opc.SnmpAgentDeviceNodes
import com.mussonindustrial.embr.snmp.agents.opc.browse.OidAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.browse.SnmpAgentNumericRootNodes
import com.mussonindustrial.embr.snmp.agents.opc.diagnostics.SnmpAgentDiagnosticNodes
import com.mussonindustrial.embr.snmp.agents.transport.SnmpAgentContext
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.WellKnownOids
import com.mussonindustrial.embr.snmp.opc.SnmpAgentStaticNodes
import com.mussonindustrial.embr.snmp.opc.StaticAddressSpace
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
            else SnmpAgentDevice.Status.of(agent.connectionState)

    private val agent = createClient()
    override val client: SnmpAgentClient = agent
    override val diagnostics: SnmpAgentDiagnostics = agent
    override val discovery: OidDiscovery = agent.discovery

    private val healthcheck = SnmpAgentHealthcheck(this)
    private val deviceAddressSpace = staticSpace(SnmpAgentDeviceNodes(this))
    private val diagnosticAddressSpace = staticSpace(SnmpAgentDiagnosticNodes(this))
    private val oidTreeRootAddressSpace = staticSpace(SnmpAgentNumericRootNodes(this))
    private val oidAddressSpace =
        OidAddressSpace(this, this, agent.model, agent.events, agent.executor, agent.clock)

    init {
        lifecycleManager.addStartupTask { SnmpGatewayContext.instance.initOpcUaServer(server) }
        lifecycleManager.addLifecycle(context)
        lifecycleManager.addLifecycle(agent)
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

    private fun staticSpace(nodes: SnmpAgentStaticNodes) =
        StaticAddressSpace(context.deviceContext, this, nodes)

    private fun createClient(): SnmpAgentClientImpl =
        SnmpAgentClientImpl(
            context,
            server.scheduledExecutorService,
            Clock.systemUTC(),
            logger,
            tuning = SnmpAgentTuning(reconnectProbe = reconnectProbe()),
        )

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
