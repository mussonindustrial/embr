package com.mussonindustrial.embr.snmp.testing

import com.mussonindustrial.embr.snmp.agents.context.ResponseCompleter
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentSession
import java.util.concurrent.CompletableFuture
import org.snmp4j.CommunityTarget
import org.snmp4j.PDU
import org.snmp4j.Snmp
import org.snmp4j.Target
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.Address
import org.snmp4j.smi.GenericAddress
import org.snmp4j.smi.OctetString
import org.snmp4j.transport.DefaultUdpTransportMapping

class LiveAgentSession(address: String) : SnmpAgentSession {

    private val snmp = Snmp(DefaultUdpTransportMapping()).apply { listen() }
    private val agentAddress: Address = GenericAddress.parse(address)

    override val readTarget: Target<Address> = communityTarget("public")
    override val writeTarget: Target<Address> = communityTarget("private")

    override fun createPdu(target: Target<Address>, type: Int): PDU =
        PDU().apply { this.type = type }

    override fun send(request: PDU, target: Target<Address>): CompletableFuture<PDU?> {
        val response = CompletableFuture<PDU?>()
        snmp.send(request, target, null, ResponseCompleter(response))
        return response
    }

    private fun communityTarget(community: String): Target<Address> =
        CommunityTarget(agentAddress, OctetString(community)).apply {
            version = SnmpConstants.version2c
            timeout = 1500
            retries = 1
        }

    companion object {
        val configuredAddress: String? =
            System.getenv("EMBR_SNMP_TEST_AGENT")?.takeUnless { it.isBlank() }
        val allowsWrites: Boolean = System.getenv("EMBR_SNMP_TEST_AGENT_WRITES") == "true"
    }
}
