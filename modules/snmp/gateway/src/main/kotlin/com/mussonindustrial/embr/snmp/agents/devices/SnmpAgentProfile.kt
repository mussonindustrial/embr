package com.mussonindustrial.embr.snmp.agents.devices

import kotlin.math.max
import kotlin.math.min

class SnmpAgentProfile(configuredMaxPduSize: Int) {

    @Volatile
    var maxRequestPduSize: Int = min(DEFAULT_MAX_PDU_SIZE, configuredMaxPduSize)
        private set

    @Volatile
    var maxResponsePduSize: Int = min(DEFAULT_MAX_PDU_SIZE, configuredMaxPduSize)
        private set

    fun useDiscoveredSizes(maxRequestSize: Int, maxResponseSize: Int) {
        maxRequestPduSize = max(MINIMUM_PDU_SIZE, maxRequestSize)
        maxResponsePduSize = max(MINIMUM_PDU_SIZE, maxResponseSize)
    }

    fun rejectResponseSize(rejectedSize: Int) {
        maxResponsePduSize = max(MINIMUM_PDU_SIZE, min(maxResponsePduSize, rejectedSize - 1))
    }

    companion object {
        const val DEFAULT_MAX_PDU_SIZE = 1400
        const val MINIMUM_PDU_SIZE = 256
    }
}
