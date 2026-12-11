package com.mussonindustrial.embr.snmp.agents.opc.diagnostics

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentLoad
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint

enum class SnmpAgentDiagnostic(
    val nodeName: String,
    val dataType: NodeId,
    val read: (SnmpAgentDevice) -> Any?,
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
    MAX_RESPONSE_PDU_SIZE(
        "MaxResponsePduSize",
        NodeIds.UInt32,
        { uint(it.client.profile.maxResponsePduSize) },
    ),
    MAX_REQUEST_PDU_SIZE(
        "MaxRequestPduSize",
        NodeIds.UInt32,
        { uint(it.client.profile.maxRequestPduSize) },
    ),
    MAX_BINDINGS_PER_REQUEST(
        "MaxBindingsPerRequest",
        NodeIds.UInt32,
        { uint(it.client.profile.maxBindingsPerRequest) },
    ),
    SUPPORTS_GET_BULK("SupportsGetBulk", NodeIds.Boolean, { it.client.profile.supportsGetBulk }),
    MAX_BULK_REPETITIONS(
        "MaxBulkRepetitions",
        NodeIds.Int32,
        { it.client.profile.maxBulkRepetitions },
    ),
    RETRY_COUNT("RetryCount", NodeIds.UInt32, { uint(it.context.readTarget.retries) }),
    QUARANTINED_OIDS("QuarantinedOids", NodeIds.UInt32, { uint(it.client.quarantine.size) }),
    OBJECT_MODEL_SIZE("ObjectModelSize", NodeIds.UInt32, { uint(it.client.model.size) }),
    LOAD("Load", NodeIds.Double, { it.load.loadPercent }),
    OVERLOAD("Overload", NodeIds.Double, { it.load.overloadPercent }),
    REQUESTS_PER_SECOND("RequestsPerSecond", NodeIds.Double, { it.load.requestsPerSecond }),
    TIMEOUTS_PER_SECOND("TimeoutsPerSecond", NodeIds.Double, { it.load.timeoutsPerSecond }),
    MEAN_RESPONSE_TIME("MeanResponseTime", NodeIds.Double, { it.load.meanResponseMillis }),
    P95_RESPONSE_TIME("P95ResponseTime", NodeIds.Double, { it.load.p95ResponseMillis }),
    MAX_REQUESTS_IN_FLIGHT(
        "MaxRequestsInFlight",
        NodeIds.Int32,
        { it.client.scheduler.maxInFlight },
    ),
    MERGED_REQUESTS("MergedRequests", NodeIds.Int64, { it.client.scheduler.mergedRequests }),
    QUEUED_REQUESTS("QueuedRequests", NodeIds.Int32, { it.client.scheduler.queuedCount }),
    DISCOVERED_OIDS("DiscoveredOids", NodeIds.Int32, { it.discovery.tree.size }),
    FAILED_DISCOVERIES("FailedDiscoveries", NodeIds.Int64, { it.discovery.failedLoadCount }),
}

private val SnmpAgentDevice.load: SnmpAgentLoad.Snapshot
    get() = client.scheduler.load.snapshot(client.scheduler.maxInFlight)
