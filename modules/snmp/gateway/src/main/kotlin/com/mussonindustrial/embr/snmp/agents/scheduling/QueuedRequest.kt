package com.mussonindustrial.embr.snmp.agents.scheduling

import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address

internal class QueuedRequest(
    val request: PDU,
    val target: Target<Address>,
    val urgency: RequestUrgency,
    val isTentative: Boolean,
    val sequence: Long,
    var isMergeable: Boolean,
    val members: List<QueuedRequest> = emptyList(),
) {
    val outcome = CompletableFuture<RequestOutcome>()
    var overlapped = false
    var isAlone = false

    val isMerged: Boolean
        get() = members.isNotEmpty()
}
