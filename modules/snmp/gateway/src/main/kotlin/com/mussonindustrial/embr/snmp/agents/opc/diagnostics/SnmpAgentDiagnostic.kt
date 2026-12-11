package com.mussonindustrial.embr.snmp.agents.opc.diagnostics

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.flow.SnmpAgentLoad
import org.eclipse.milo.opcua.sdk.core.ValueRanks
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint

enum class SnmpAgentDiagnostic(
    val nodeName: String,
    val dataType: NodeId,
    val read: (SnmpAgentDevice) -> Any?,
    val valueRank: Int = ValueRanks.Scalar,
) {
    ADDRESS("Address", NodeIds.String, { it.context.snmpConfig.connectivity.address }),
    STATUS("Status", NodeIds.String, { it.status.toString() }),
    CONNECTED("Connected", NodeIds.Boolean, { it.status == SnmpAgentDevice.Status.CONNECTED }),
    PENDING_ASYNC_REQUESTS(
        "PendingAsyncRequests",
        NodeIds.UInt32,
        { uint(it.context.snmp.pendingAsyncRequestCount) },
    ),
    PENDING_SYNC_REQUESTS(
        "PendingSyncRequests",
        NodeIds.UInt32,
        { uint(it.context.snmp.pendingSyncRequestCount) },
    ),
    RETRY_COUNT("RetryCount", NodeIds.UInt32, { uint(it.context.readTarget.retries) }),
    LOAD("Load", NodeIds.Double, { it.load.loadPercent }),
    OVERLOAD("Overload", NodeIds.Double, { it.load.overloadPercent }),
    REQUESTS_PER_SECOND("RequestsPerSecond", NodeIds.Double, { it.load.requestsPerSecond }),
    TIMEOUTS_PER_SECOND("TimeoutsPerSecond", NodeIds.Double, { it.load.timeoutsPerSecond }),
    MEAN_RESPONSE_TIME("MeanResponseTime", NodeIds.Double, { it.load.meanResponseMillis }),
    P95_RESPONSE_TIME("P95ResponseTime", NodeIds.Double, { it.load.p95ResponseMillis }),
    MERGED_REQUESTS("MergedRequests", NodeIds.Int64, { it.diagnostics.mergedRequests }),
    ADAPTATIONS("Adaptations", NodeIds.Int64, { it.diagnostics.adaptations.count }),
    LAST_ADAPTATION(
        "LastAdaptation",
        NodeIds.String,
        { it.diagnostics.adaptations.latest?.description.orEmpty() },
    ),
    ADAPTATION_HISTORY(
        "AdaptationHistory",
        NodeIds.String,
        { device ->
            device.diagnostics.adaptations
                .entries()
                .asReversed()
                .map { it.description }
                .toTypedArray()
        },
        ValueRanks.OneDimension,
    ),
    QUEUED_REQUESTS("QueuedRequests", NodeIds.Int32, { it.diagnostics.queuedRequests }),
    DISCOVERED_OIDS("DiscoveredOids", NodeIds.Int32, { it.discovery.tree.size }),
    FAILED_DISCOVERIES("FailedDiscoveries", NodeIds.Int64, { it.discovery.failedLoadCount }),
}

private val SnmpAgentDevice.load: SnmpAgentLoad.Snapshot
    get() = diagnostics.load
