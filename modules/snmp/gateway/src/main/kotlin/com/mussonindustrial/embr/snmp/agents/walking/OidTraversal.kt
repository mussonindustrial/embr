package com.mussonindustrial.embr.snmp.agents.walking

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import org.snmp4j.PDU

internal interface OidTraversal {

    val priority: RequestPriority

    fun requestAt(cursor: Oid): PDU

    fun isInScope(oid: Oid): Boolean

    fun recordReachesLimit(result: OidValue<SnmpResult>): Boolean

    fun cursorAfter(oid: Oid): Oid?

    fun smallerRequestThan(request: PDU): PDU? = null

    fun isUnusable(request: PDU, response: PDU): Boolean = false

    fun onSmallerAnswered() {}
}
