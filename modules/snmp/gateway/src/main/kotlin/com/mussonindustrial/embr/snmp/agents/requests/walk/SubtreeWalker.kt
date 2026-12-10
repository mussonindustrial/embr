package com.mussonindustrial.embr.snmp.agents.requests.walk

import com.mussonindustrial.embr.snmp.agents.channel.AgentChannel
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class SubtreeWalker(private val channel: AgentChannel) {

    fun walk(request: WalkRequest): CompletableFuture<WalkResult> =
        step(request, request.startAfter, mutableListOf())

    private fun step(
        request: WalkRequest,
        cursor: OID,
        leaves: MutableList<VariableBinding>,
    ): CompletableFuture<WalkResult> {
        val pdu = createPdu(cursor, request.leafLimit - leaves.size)
        val mayRetryWithFewerRepetitions = pdu.type == PDU.GETBULK && pdu.maxRepetitions > 1
        return channel
            .send(pdu, channel.readTarget, request.priority, mayRetryWithFewerRepetitions)
            .thenCompose { response ->
                if (response == null && mayRetryWithFewerRepetitions) {
                    channel.profile.rejectBulkRepetitions(pdu.maxRepetitions)
                    return@thenCompose step(request, cursor, leaves)
                }
                val end = collect(request, cursor, response, leaves)
                if (end != null) completed(WalkResult(leaves, end))
                else step(request, leaves.last().oid, leaves)
            }
    }

    private fun collect(
        request: WalkRequest,
        cursor: OID,
        response: PDU?,
        leaves: MutableList<VariableBinding>,
    ): WalkEnd? {
        if (response == null) return WalkEnd.NO_RESPONSE
        if (response.errorStatus == PDU.noSuchName) return WalkEnd.SUBTREE_EXHAUSTED
        if (response.errorStatus != PDU.noError) return WalkEnd.AGENT_ERROR
        if (response.variableBindings.isEmpty()) return WalkEnd.SUBTREE_EXHAUSTED

        var previous = cursor
        response.variableBindings.forEach { binding ->
            when {
                binding.isException || !binding.oid.startsWith(request.root) ->
                    return WalkEnd.SUBTREE_EXHAUSTED
                binding.oid <= previous -> return WalkEnd.OUT_OF_ORDER
            }
            leaves += binding
            previous = binding.oid
            if (leaves.size >= request.leafLimit) return WalkEnd.LEAF_LIMIT_REACHED
        }
        return null
    }

    private fun createPdu(cursor: OID, remainingLeaves: Int): PDU {
        val usesGetBulk = channel.readTarget.version != SnmpConstants.version1
        return channel.createReadPdu(if (usesGetBulk) PDU.GETBULK else PDU.GETNEXT).apply {
            add(VariableBinding(cursor))
            if (usesGetBulk) maxRepetitions = repetitionsFor(cursor, remainingLeaves)
        }
    }

    private fun repetitionsFor(cursor: OID, remainingLeaves: Int): Int {
        val estimatedBindingSize = cursor.size() + ESTIMATED_BINDING_OVERHEAD
        val fitting = channel.profile.maxResponsePduSize / estimatedBindingSize
        return fitting.coerceIn(1, channel.profile.maxBulkRepetitions).coerceAtMost(remainingLeaves)
    }

    private companion object {
        const val ESTIMATED_BINDING_OVERHEAD = 24
    }
}
