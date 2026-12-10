package com.mussonindustrial.embr.snmp.agents.devices

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.SnmpGatewayContext
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import com.mussonindustrial.embr.snmp.agents.opc.DeviceAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.DiagnosticAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.MethodAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.ObjectModelAddressSpace
import com.mussonindustrial.embr.snmp.agents.opc.OidAddressSpace
import com.mussonindustrial.embr.snmp.agents.requests.PduSizeDiscovery
import com.mussonindustrial.embr.snmp.agents.requests.SnmpReader
import com.mussonindustrial.embr.snmp.agents.requests.SnmpWriter
import com.mussonindustrial.embr.snmp.model.ConcurrentObjectModel
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.Snmp4jOid
import com.mussonindustrial.embr.snmp.model.SnmpResult
import com.mussonindustrial.embr.snmp.model.toOidResult
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import java.util.concurrent.TimeUnit
import kotlin.collections.map
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.Lifecycle
import org.eclipse.milo.opcua.sdk.server.LifecycleManager
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.snmp4j.util.TableUtils
import org.snmp4j.util.TreeEvent
import org.snmp4j.util.TreeListener
import org.snmp4j.util.TreeUtils

class SnmpAgentDeviceImpl<T : SnmpAgentConfig>(override val context: SnmpAgentContext<T>) :
    AddressSpaceComposite(context.deviceContext.server), SnmpAgentDevice {

    val lifecycleManager = LifecycleManager()

    val logger: LoggerEx = context.logger.createSubLogger(this::class.java)

    override var status: SnmpAgentDevice.Status = SnmpAgentDevice.Status.DISCONNECTED
        private set

    override val model = ConcurrentObjectModel()
    override val profile by lazy { SnmpAgentProfile(context.readTarget.maxSizeRequestPDU) }
    private val reader by lazy { SnmpReader(context, profile, model) }
    private val writer = SnmpWriter(this)
    private val pduSizeDiscovery by lazy { PduSizeDiscovery(context, profile) }

    val healthcheck = Healthcheck()

    val deviceAddressSpace = DeviceAddressSpace(context.deviceContext, this)
    val diagnosticAddressSpace = DiagnosticAddressSpace(this, this)
    val oidAddressSpace = OidAddressSpace(this, this)
    val objectModelAddressSpace = ObjectModelAddressSpace(this, this)
    val methodAddressSpace = MethodAddressSpace(this, this)

    init {
        lifecycleManager.addStartupTask { SnmpGatewayContext.instance.initOpcUaServer(server) }
        lifecycleManager.addLifecycle(context)
        lifecycleManager.addLifecycle(deviceAddressSpace)
        lifecycleManager.addLifecycle(diagnosticAddressSpace)
        lifecycleManager.addLifecycle(methodAddressSpace)
        lifecycleManager.addLifecycle(objectModelAddressSpace)
        lifecycleManager.addLifecycle(oidAddressSpace)
        lifecycleManager.addLifecycle(healthcheck)
        lifecycleManager.addStartupTask {
            context.deviceContext.gatewayContext.executionManager.executeOnce {
                pduSizeDiscovery.discoverIfNeeded()
                learnObjectModel()
                onDataItemsCreated(
                    context.deviceContext.subscriptionModel.getDataItems(
                        context.deviceContext.name,
                    ),
                )
            }
        }
    }

    val treeUtils = TreeUtils(context.snmp, context.pduFactory)
    val tableUtils = TableUtils(context.snmp, context.pduFactory)

    override fun getStatus(): String {
        return status.toString()
    }

    override fun startup() {
        logger.debug("Starting up...")
        try {
            lifecycleManager.startup()
            SnmpGatewayContext.instance.agentRegistry.register(this)
        } catch (e: Throwable) {
            status = SnmpAgentDevice.Status.FAULTED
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
        return reader.get(reads).map { model.observe(it) }
    }

    override fun write(writes: List<Pair<Oid, Any?>>): List<OidValue<StatusCode>> {
        return writer.set(writes)
    }

    override fun walk(roots: List<Oid>): List<OidValue<DataValue>> {
        return walkRaw(roots).map { model.observe(it) }
    }

    override fun readTable(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): List<List<OidValue<DataValue>>> {
        return readTableRaw(columns, lowerBoundIndex, upperBoundIndex).map {
            it.map { result -> model.observe(result) }
        }
    }

    fun walkRaw(roots: List<Oid>): List<OidValue<SnmpResult>> {
        val results = treeUtils.walk(context.readTarget, roots.map { it.toSnmp4j() }.toTypedArray())
        return results.flatMap {
            it.variableBindings?.map { binding -> binding.toOidResult() } ?: listOf()
        }
    }

    fun walkAsync(roots: List<Oid>, listener: WalkListener) {
        treeUtils.walk(
            context.readTarget,
            roots.map { it.toSnmp4j() }.toTypedArray(),
            context,
            object : TreeListener {

                override fun next(event: TreeEvent): Boolean {
                    event.variableBindings?.forEach { binding ->
                        listener.receiveEvent(binding.toOidResult())
                    }
                    return true
                }

                override fun isFinished(): Boolean = false

                override fun finished(event: TreeEvent) {}
            },
        )
    }

    fun readTableRaw(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): List<List<OidValue<SnmpResult>>> {
        val results =
            tableUtils.getTable(
                context.readTarget,
                columns.map { it.toSnmp4j() }.toTypedArray(),
                lowerBoundIndex?.toSnmp4j(),
                upperBoundIndex?.toSnmp4j(),
            )
        return results.mapNotNull { it.columns?.mapNotNull { binding -> binding?.toOidResult() } }
    }

    fun interface WalkListener {
        fun receiveEvent(result: OidValue<SnmpResult>)
    }

    fun learnObjectModel() {
        walkAsync(listOf(Snmp4jOid("1"))) { model.observe(it) }
    }

    inner class Healthcheck : Lifecycle {

        private val taskOwner = "healthcheck"
        private val taskName = context.deviceContext.name

        override fun startup() {
            if (!canDoHealthCheck()) {
                logger.debug("Health check disabled, skipping scheduling...")
                status = SnmpAgentDevice.Status.UNKNOWN
                return
            }

            logger.debug("Starting health check...")
            SnmpGatewayContext.instance.snmpExecutionManager.registerAtFixedRateWithInitialDelay(
                taskOwner,
                taskName,
                this::doHealthcheck,
                context.snmpConfig.healthcheck.frequency ?: 10000,
                TimeUnit.MILLISECONDS,
                1000,
            )
        }

        override fun shutdown() {
            SnmpGatewayContext.instance.snmpExecutionManager.unRegister(taskOwner, taskName)
        }

        fun canDoHealthCheck(): Boolean {
            context.snmpConfig.healthcheck.frequency.let {
                if (it == null || it <= 0) {
                    return false
                }
            }

            context.snmpConfig.healthcheck.oid.let {
                if (it == null || it.isEmpty()) {
                    return false
                }
            }

            return true
        }

        private fun doHealthcheck() {
            logger.trace("Starting health check.")
            if (!canDoHealthCheck()) {
                status = SnmpAgentDevice.Status.UNKNOWN
                return
            }

            val response = read(listOf(Snmp4jOid(context.snmpConfig.healthcheck.oid!!))).first()
            val isGood = response.value.statusCode.isGood
            logger.trace("Health check result: $isGood")

            status =
                if (isGood) {
                    pduSizeDiscovery.discoverIfNeeded()
                    SnmpAgentDevice.Status.CONNECTED
                } else {
                    SnmpAgentDevice.Status.DISCONNECTED
                }
        }
    }
}
