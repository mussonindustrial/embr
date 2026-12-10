package com.mussonindustrial.embr.snmp.agents.devices

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.SnmpGatewayContext
import com.mussonindustrial.embr.snmp.agents.channel.AgentChannel
import com.mussonindustrial.embr.snmp.agents.channel.PduSizeDiscovery
import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import com.mussonindustrial.embr.snmp.agents.discovery.OidDiscovery
import com.mussonindustrial.embr.snmp.agents.objects.BoundedObjectModel
import com.mussonindustrial.embr.snmp.agents.objects.toOidResult
import com.mussonindustrial.embr.snmp.agents.opc.DeviceAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.browse.OidAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.browse.OidTreeRootAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.diagnostics.DiagnosticAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.methods.MethodAddressSpace
import com.mussonindustrial.embr.snmp.agents.requests.get.SnmpReader
import com.mussonindustrial.embr.snmp.agents.requests.set.SnmpWriter
import com.mussonindustrial.embr.snmp.agents.requests.walk.SubtreeWalker
import com.mussonindustrial.embr.snmp.agents.requests.walk.TableReader
import com.mussonindustrial.embr.snmp.agents.requests.walk.WalkRequest
import com.mussonindustrial.embr.snmp.agents.scheduling.AgentRequestScheduler
import com.mussonindustrial.embr.snmp.agents.scheduling.ReconnectListener
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.session.Snmp4jAgentSession
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.util.allOf
import java.time.Clock
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.LifecycleManager
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode

class SnmpAgentDeviceImpl<T : SnmpAgentConfig>(override val context: SnmpAgentContext<T>) :
    AddressSpaceComposite(context.deviceContext.server), SnmpAgentDevice {

    val lifecycleManager = LifecycleManager()

    val logger: LoggerEx = context.logger.createSubLogger(this::class.java)

    @Volatile private var hasFaulted = false

    override val status: SnmpAgentDevice.Status
        get() =
            if (hasFaulted) SnmpAgentDevice.Status.FAULTED
            else SnmpAgentDevice.Status.of(scheduler.connection.state)

    override val model = BoundedObjectModel()
    override val profile by lazy { SnmpAgentProfile(context.readTarget.maxSizeRequestPDU) }
    private val session = Snmp4jAgentSession(context)
    private val channel by lazy {
        AgentChannel(session, createScheduler(), profile, model, logger)
    }
    private val reader by lazy { SnmpReader(channel) }
    private val writer by lazy { SnmpWriter(channel, reader) }
    private val pduSizeDiscovery by lazy { PduSizeDiscovery(channel) }
    private val walker by lazy { SubtreeWalker(channel) }
    private val tableReader by lazy { TableReader(walker) }
    override val discovery by lazy { OidDiscovery(channel, reader, Clock.systemUTC()) }
    override val scheduler: AgentRequestScheduler
        get() = channel.scheduler

    val healthcheck = SnmpAgentHealthcheck(this)

    val deviceAddressSpace = DeviceAddressSpace(context.deviceContext, this)
    val diagnosticAddressSpace = DiagnosticAddressSpace(this, this)
    val oidAddressSpace = OidAddressSpace(this, this)
    val oidTreeRootAddressSpace = OidTreeRootAddressSpace(this, this)
    val methodAddressSpace = MethodAddressSpace(this, this)

    init {
        lifecycleManager.addStartupTask { SnmpGatewayContext.instance.initOpcUaServer(server) }
        lifecycleManager.addLifecycle(context)
        lifecycleManager.addLifecycle(deviceAddressSpace)
        lifecycleManager.addLifecycle(diagnosticAddressSpace)
        lifecycleManager.addLifecycle(methodAddressSpace)
        lifecycleManager.addLifecycle(oidTreeRootAddressSpace)
        lifecycleManager.addLifecycle(oidAddressSpace)
        lifecycleManager.addLifecycle(healthcheck)
        lifecycleManager.addStartupTask {
            context.deviceContext.gatewayContext.executionManager.executeOnce {
                onDataItemsCreated(
                    context.deviceContext.subscriptionModel.getDataItems(
                        context.deviceContext.name,
                    ),
                )
            }
            prepareAgent()
        }
        lifecycleManager.addStartupTask { scheduleIdleSubtreeEviction() }
        lifecycleManager.addShutdownTask { idleSubtreeEviction?.cancel(false) }
    }

    private var idleSubtreeEviction: ScheduledFuture<*>? = null

    private fun scheduleIdleSubtreeEviction() {
        idleSubtreeEviction =
            server.scheduledExecutorService.scheduleAtFixedRate(
                { discovery.forgetIdleSubtrees() },
                1,
                1,
                TimeUnit.MINUTES,
            )
    }

    private fun prepareAgent() {
        pduSizeDiscovery
            .discoverIfNeeded()
            .thenCompose { discovery.warmUp() }
            .whenComplete { _, error ->
                error?.let { logger.warn("Preparing the agent for browsing failed.", it) }
            }
    }

    private fun createScheduler() =
        AgentRequestScheduler(session, server.scheduledExecutorService, Clock.systemUTC(), logger)
            .apply { connection.addReconnectListener(PrepareAgentOnReconnect()) }

    private inner class PrepareAgentOnReconnect : ReconnectListener {
        override fun onReconnected() = prepareAgent()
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

    override fun read(reads: List<Oid>): List<OidValue<DataValue>> {
        return reader.get(reads).join().map { model.observe(it) }
    }

    override fun write(writes: List<Pair<Oid, Any?>>): List<OidValue<StatusCode>> {
        return writer.set(writes).join()
    }

    override fun walk(roots: List<Oid>): List<OidValue<DataValue>> {
        val walks = roots.map {
            walker.walk(WalkRequest(it.toSnmp4j(), RequestPriority.INTERACTIVE))
        }
        val leaves = walks.allOf().join().flatMap { it.leaves }
        return leaves.map { model.observe(it.toOidResult()) }
    }

    override fun readTable(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): List<List<OidValue<DataValue>>> {
        val rows = tableReader.read(columns, lowerBoundIndex, upperBoundIndex).join()
        return rows.map { row -> row.map { model.observe(it) } }
    }
}
