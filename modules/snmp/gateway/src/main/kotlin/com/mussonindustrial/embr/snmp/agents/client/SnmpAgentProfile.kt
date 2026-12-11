package com.mussonindustrial.embr.snmp.agents.client

import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Duration
import kotlin.math.max
import kotlin.math.min

class SnmpAgentProfile {

    @Volatile
    var maxRequestPduSize: Int = STARTING_PDU_SIZE
        private set

    @Volatile
    var maxResponsePduSize: Int = STARTING_PDU_SIZE
        private set

    @Volatile
    var maxBindingsPerRequest: Int = UNLIMITED_BINDINGS
        private set

    @Volatile
    var supportsGetBulk: Boolean = false
        private set

    @Volatile
    var maxBulkRepetitions: Int = 1
        private set

    @Synchronized
    fun use(capabilities: Capabilities) {
        maxRequestPduSize = max(MINIMUM_PDU_SIZE, capabilities.maxRequestPduSize)
        maxResponsePduSize = max(MINIMUM_PDU_SIZE, capabilities.maxResponsePduSize)
        maxBindingsPerRequest = max(1, capabilities.maxBindingsPerRequest)
        supportsGetBulk = capabilities.supportsGetBulk
        maxBulkRepetitions = max(1, capabilities.maxBulkRepetitions)
    }

    @Synchronized
    fun limitResponseSize(size: Int): Boolean {
        val limited = max(MINIMUM_PDU_SIZE, min(maxResponsePduSize, size))
        val isLower = limited < maxResponsePduSize
        maxResponsePduSize = limited
        return isLower
    }

    @Synchronized
    fun limitBindingsPerRequest(bindings: Int): Boolean {
        val limited = max(1, min(maxBindingsPerRequest, bindings))
        val isLower = limited < maxBindingsPerRequest
        maxBindingsPerRequest = limited
        return isLower
    }

    @Synchronized
    fun disableGetBulk(): Boolean {
        val wasSupported = supportsGetBulk
        supportsGetBulk = false
        return wasSupported
    }

    data class Capabilities(
        val maxRequestPduSize: Int,
        val maxResponsePduSize: Int,
        val maxBindingsPerRequest: Int,
        val supportsGetBulk: Boolean,
        val maxBulkRepetitions: Int,
    )

    companion object {
        const val STARTING_PDU_SIZE = 300
        const val MINIMUM_PDU_SIZE = 256
        const val MAX_BULK_REPETITIONS = 25
        const val UNLIMITED_BINDINGS = Int.MAX_VALUE
        const val INITIAL_REQUESTS_IN_FLIGHT = 1
        const val MAX_REQUESTS_IN_FLIGHT = 8
        val CONCURRENCY_PROBE_BACKOFF = Backoff(Duration.ofMinutes(1), Duration.ofMinutes(30))
        val MIN_BACKGROUND_INTERVAL: Duration = Duration.ofMillis(100)
        const val UNANSWERED_REQUESTS_BEFORE_RECONNECT = 3
        val RECONNECT_BACKOFF = Backoff(Duration.ofSeconds(5), Duration.ofSeconds(60))
        val QUARANTINE_BACKOFF = Backoff(Duration.ofSeconds(5), Duration.ofMinutes(5))
        val MISSING_OID_BACKOFF = Backoff(Duration.ofSeconds(5), Duration.ofMinutes(1))
        const val QUARANTINE_CAPACITY = 10_000
        val REDISCOVERY_BACKOFF = Backoff(Duration.ofMinutes(10), Duration.ofHours(4))
        val LOAD_WINDOW: Duration = Duration.ofMinutes(1)
    }
}
