package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestMergePolicy
import com.mussonindustrial.embr.snmp.agents.transport.SnmpAgentSession
import com.mussonindustrial.embr.snmp.util.toOid
import org.snmp4j.PDU

class ReadMergePolicy(
    private val session: SnmpAgentSession,
    private val packer: PduPacker,
) : RequestMergePolicy {

    override fun allows(requests: List<PDU>): Boolean {
        val oids =
            requests
                .flatMap { request -> request.variableBindings.map { it.oid.toOid() } }
                .distinct()
        if (TableRun.split(oids).first.isNotEmpty()) return false
        val emptyGetSize = session.createPdu(session.readTarget, PDU.GET).berLength
        return packer.fits(oids, emptyGetSize, packer::sizeOf)
    }
}
