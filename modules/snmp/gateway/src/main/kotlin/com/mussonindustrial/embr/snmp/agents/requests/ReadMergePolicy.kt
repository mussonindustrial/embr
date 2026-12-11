package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestMergePolicy
import com.mussonindustrial.embr.snmp.util.toOid
import org.snmp4j.PDU

class ReadMergePolicy(private val client: SnmpAgentClient) : RequestMergePolicy {

    override fun allows(requests: List<PDU>): Boolean {
        val oids =
            requests
                .flatMap { request -> request.variableBindings.map { it.oid.toOid() } }
                .distinct()
        if (client.profile.supportsGetBulk && TableRun.split(oids).first.isNotEmpty()) return false
        val packer = client.packer
        return packer.fits(oids, client.createReadPdu(PDU.GET).berLength, packer::sizeOf)
    }
}
