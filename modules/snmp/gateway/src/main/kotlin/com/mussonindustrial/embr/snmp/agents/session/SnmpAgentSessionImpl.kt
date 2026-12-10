package com.mussonindustrial.embr.snmp.agents.session

import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address

class SnmpAgentSessionImpl(private val context: SnmpAgentContext<*>) : SnmpAgentSession {

    private val logger = context.logger.createSubLogger(SnmpAgentSessionImpl::class.java)

    override val readTarget: Target<Address>
        get() = context.readTarget

    override val writeTarget: Target<Address>?
        get() = context.writeTarget

    override fun createPdu(target: Target<Address>, type: Int): PDU =
        context.pduFactory.createPDU(target).apply { this.type = type }

    override fun send(request: PDU, target: Target<Address>): CompletableFuture<PDU?> {
        val response = CompletableFuture<PDU?>()
        try {
            context.snmp.send(request, target, null, ResponseCompleter(response))
        } catch (e: Exception) {
            logger.debug("Sending ${PDU.getTypeString(request.type)} failed: ${e.message}", e)
            response.complete(null)
        }
        return response
    }
}
