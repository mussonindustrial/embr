package com.mussonindustrial.embr.snmp.agents.opc.diagnostics

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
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
    MAX_BULK_REPETITIONS(
        "MaxBulkRepetitions",
        NodeIds.Int32,
        { it.client.profile.maxBulkRepetitions },
    ),
    RETRY_COUNT("RetryCount", NodeIds.UInt32, { uint(it.context.readTarget.retries) }),
    OBJECT_MODEL_SIZE("ObjectModelSize", NodeIds.UInt32, { uint(it.client.model.size) }),
    QUEUED_REQUESTS("QueuedRequests", NodeIds.Int32, { it.client.scheduler.queuedCount }),
    DISCOVERED_OIDS("DiscoveredOids", NodeIds.Int32, { it.discovery.tree.size }),
    FAILED_DISCOVERIES("FailedDiscoveries", NodeIds.Int64, { it.discovery.failedLoadCount }),
}
