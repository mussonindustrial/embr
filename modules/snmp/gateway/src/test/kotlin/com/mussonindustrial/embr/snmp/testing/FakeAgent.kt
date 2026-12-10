package com.mussonindustrial.embr.snmp.testing

import com.mussonindustrial.embr.snmp.agents.session.SnmpAgentSession
import java.time.Duration
import java.util.TreeMap
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.snmp4j.CommunityTarget
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.Address
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString
import org.snmp4j.smi.UdpAddress
import org.snmp4j.smi.Variable

class FakeAgent(snmpVersion: Int = SnmpConstants.version2c) : SnmpAgentSession {

    val mib = TreeMap<OID, Variable>()
    val writable = mutableSetOf<OID>()
    val requests = CopyOnWriteArrayList<PDU>()
    private val responder = FakeAgentResponder(mib, writable)
    private val executor = Executors.newScheduledThreadPool(4)
    private val inFlight = AtomicInteger()
    private val peakInFlight = AtomicInteger()

    @Volatile var isReachable = true
    @Volatile var failsToSend = false
    @Volatile var responseDelay: Duration = Duration.ZERO

    var maxResponseSize: Int by responder::maxResponseSize
    var answersOversizedWithTooBig: Boolean by responder::answersOversizedWithTooBig
    var maxBulkRepetitionsAnswered: Int by responder::maxBulkRepetitionsAnswered
    var nextSetErrorStatus: Int? by responder::nextSetErrorStatus

    val peakConcurrentRequests: Int
        get() = peakInFlight.get()

    override val readTarget: Target<Address> = communityTarget("public", snmpVersion)
    override val writeTarget: Target<Address>? = communityTarget("private", snmpVersion)

    override fun createPdu(target: Target<Address>, type: Int): PDU =
        PDU().apply { this.type = type }

    override fun send(request: PDU, target: Target<Address>): CompletableFuture<PDU?> {
        check(!failsToSend) { "The transport failed to send." }
        val received = request.throughBer()
        requests += received
        peakInFlight.accumulateAndGet(inFlight.incrementAndGet(), ::maxOf)
        val response = CompletableFuture<PDU?>()
        executor.schedule(
            {
                inFlight.decrementAndGet()
                response.complete(if (isReachable) responder.respond(received) else null)
            },
            responseDelay.toMillis(),
            TimeUnit.MILLISECONDS,
        )
        return response
    }

    fun requestedOids(): List<String> = requests.flatMap { request ->
        request.variableBindings.map { it.oid.toDottedString() }
    }

    private fun communityTarget(community: String, snmpVersion: Int): Target<Address> =
        CommunityTarget<Address>(UdpAddress("127.0.0.1/161"), OctetString(community)).apply {
            version = snmpVersion
        }
}
