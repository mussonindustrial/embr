package com.mussonindustrial.embr.snmp.agents.capabilities

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.CapabilitiesDiscovered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.CapabilityLowered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.GetBulkFailedWhereGetNextAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.LossAboveSize
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OnlySingleOidsAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ResponseTooBig
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Output
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentState
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey.GETBULK
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey.MAX_BINDINGS
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey.MAX_REPETITIONS
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey.MAX_REQUEST_SIZE
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey.MAX_RESPONSE_SIZE
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateOwner
import kotlin.math.max
import kotlin.math.min

class SnmpAgentProfile(starting: Capabilities = STARTING_CAPABILITIES) : SnmpAgentStateOwner {

    private val maxRequestSize = SnmpAgentState(MAX_REQUEST_SIZE, starting.maxRequestPduSize)
    private val maxResponseSize = SnmpAgentState(MAX_RESPONSE_SIZE, starting.maxResponsePduSize)
    private val maxBindings = SnmpAgentState(MAX_BINDINGS, starting.maxBindingsPerRequest)
    private val getBulk = SnmpAgentState(GETBULK, starting.supportsGetBulk)
    private val maxRepetitions = SnmpAgentState(MAX_REPETITIONS, starting.maxBulkRepetitions)

    val maxRequestPduSize: Int
        get() = maxRequestSize.value

    val maxResponsePduSize: Int
        get() = maxResponseSize.value

    val maxBindingsPerRequest: Int
        get() = maxBindings.value

    val supportsGetBulk: Boolean
        get() = getBulk.value

    val maxBulkRepetitions: Int
        get() = maxRepetitions.value

    override val owns =
        listOf(maxRequestSize, maxResponseSize, maxBindings, getBulk, maxRepetitions)

    override val handlers =
        handlers(this) {
            on<CapabilitiesDiscovered> { use(it.capabilities) }
            on<ResponseTooBig> { tooBig(it) }
            on<OnlySingleOidsAnswered> { lowerBindings(1, "the agent answered only single OIDs") }
            on<LossAboveSize> {
                lowerResponseSize(it.size, "replies over ${it.size} bytes were lost")
            }
            on<GetBulkFailedWhereGetNextAnswered> { disableGetBulk() }
        }

    private fun Output.use(capabilities: Capabilities) {
        val because = "capabilities were discovered"
        update(maxRequestSize, max(MINIMUM_PDU_SIZE, capabilities.maxRequestPduSize), because)
        update(maxResponseSize, max(MINIMUM_PDU_SIZE, capabilities.maxResponsePduSize), because)
        update(maxBindings, max(1, capabilities.maxBindingsPerRequest), because)
        update(getBulk, capabilities.supportsGetBulk, because)
        update(maxRepetitions, max(1, capabilities.maxBulkRepetitions), because)
    }

    private fun Output.tooBig(event: ResponseTooBig) {
        val because = "the agent said a response was too big"
        val canHalveBindings = event.estimatedSize <= MINIMUM_PDU_SIZE && event.bindings > 1
        val loweredBindings = canHalveBindings && lowerBindings(event.bindings / 2, because)
        lowerResponseSize(event.estimatedSize - 1, because, report = !loweredBindings)
    }

    private fun Output.lowerResponseSize(size: Int, because: String, report: Boolean = true) {
        val lowered = min(maxResponsePduSize, max(MINIMUM_PDU_SIZE, size))
        if (update(maxResponseSize, lowered, because) && report) reportLowered(because)
    }

    private fun Output.lowerBindings(bindings: Int, because: String): Boolean {
        val lowered = min(maxBindingsPerRequest, max(1, bindings))
        val isLower = update(maxBindings, lowered, because)
        if (isLower) reportLowered(because)
        return isLower
    }

    private fun Output.disableGetBulk() {
        val because = "GETBULK failed where GETNEXT answered"
        if (update(getBulk, false, because)) reportLowered(because)
    }

    private fun Output.reportLowered(because: String) = publish(CapabilityLowered(because))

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
        val STARTING_CAPABILITIES =
            Capabilities(STARTING_PDU_SIZE, STARTING_PDU_SIZE, UNLIMITED_BINDINGS, false, 1)
    }
}
