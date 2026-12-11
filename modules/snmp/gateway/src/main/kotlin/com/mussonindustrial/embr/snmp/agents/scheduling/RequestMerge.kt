package com.mussonindustrial.embr.snmp.agents.scheduling

import java.util.PriorityQueue
import org.snmp4j.PDU
import org.snmp4j.smi.VariableBinding

internal object RequestMerge {

    fun absorb(
        first: QueuedRequest,
        queue: PriorityQueue<QueuedRequest>,
        policy: RequestMergePolicy,
    ): QueuedRequest {
        if (!first.isMergeable) return first
        val members = mutableListOf(first)
        queue
            .filter {
                it.isMergeable &&
                    it.urgency.priority == first.urgency.priority &&
                    it.target == first.target
            }
            .sortedWith(queue.comparator())
            .forEach { candidate ->
                if (policy.allows((members + candidate).map { it.request })) members += candidate
            }
        if (members.size == 1) return first
        queue.removeAll(members.drop(1).toSet())
        return QueuedRequest(
            mergedRequest(members),
            first.target,
            RequestUrgency(
                first.urgency.priority,
                members.mapNotNull { it.urgency.deadline }.minOrNull(),
            ),
            isTentative = true,
            sequence = first.sequence,
            isMergeable = false,
            members = members,
        )
    }

    fun split(merged: QueuedRequest, response: PDU): List<Pair<QueuedRequest, PDU>>? {
        if (response.errorStatus != PDU.noError) return null
        val byOid = response.variableBindings.associateBy { it.oid }
        if (byOid.size != merged.request.size()) return null
        return merged.members.map { member ->
            val bindings = member.request.variableBindings.map { byOid[it.oid] ?: return null }
            member to
                PDU().apply {
                    type = PDU.RESPONSE
                    bindings.forEach { add(it) }
                }
        }
    }

    private fun mergedRequest(members: List<QueuedRequest>): PDU =
        (members.first().request.clone() as PDU).apply {
            clear()
            type = PDU.GET
            members
                .flatMap { member -> member.request.variableBindings.map { it.oid } }
                .distinct()
                .forEach { add(VariableBinding(it)) }
        }
}
