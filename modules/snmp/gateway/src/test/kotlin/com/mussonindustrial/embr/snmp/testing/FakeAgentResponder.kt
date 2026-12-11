package com.mussonindustrial.embr.snmp.testing

import java.util.TreeMap
import org.snmp4j.PDU
import org.snmp4j.smi.Null
import org.snmp4j.smi.OID
import org.snmp4j.smi.Variable
import org.snmp4j.smi.VariableBinding

class FakeAgentResponder(
    private val mib: TreeMap<OID, Variable>,
    private val writable: Set<OID>,
) {
    var maxResponseSize = 65535
    var answersOversizedWithTooBig = true
    var maxBulkRepetitionsAnswered = Int.MAX_VALUE
    var maxBindingsAnswered = Int.MAX_VALUE
    var getBulkRefusal: GetBulkRefusal? = null
    var mergesTableRows = false
    var getBulkAnomaly: GetBulkAnomaly? = null
    val unansweredOids = mutableSetOf<OID>()
    val failingOids = mutableSetOf<OID>()
    var nextSetErrorStatus: Int? = null

    fun respond(request: PDU): PDU? {
        if (request.size() > maxBindingsAnswered) return null
        if (request.variableBindings.any { it.oid in unansweredOids }) return null
        if (request.variableBindings.any { it.oid in failingOids }) return error(PDU.genErr, 0)
        return when (request.type) {
            PDU.GET -> fitOrTooBig(answer(merged(request.variableBindings.map { it.oid })))
            PDU.GETNEXT -> fitOrTooBig(answer(request.variableBindings.map { next(it.oid) }))
            PDU.GETBULK -> getBulk(request)
            PDU.SET -> set(request)
            else -> error(PDU.genErr, 0)
        }
    }

    private fun get(oid: OID) = VariableBinding(oid, mib[oid] ?: Null.noSuchObject)

    private fun merged(oids: List<OID>): List<VariableBinding> {
        if (!mergesTableRows) return oids.map { get(it) }
        val highestRows =
            oids
                .filter { it.isTableCell() }
                .groupBy { it.entry() }
                .mapValues { (_, cells) ->
                    cells.maxOf { it.last() }
                }
        return oids.map { oid ->
            val highest = highestRows[oid.entry()]
            if (!oid.isTableCell() || highest == null) return@map get(oid)
            val column = OID(oid.value.copyOf(oid.size() - 1))
            VariableBinding(oid, mib[column.append(highest)] ?: Null.noSuchInstance)
        }
    }

    private fun OID.isTableCell(): Boolean = size() > 2 && last() != 0

    private fun OID.entry(): OID = OID(value.copyOf(size() - 2))

    private fun next(oid: OID): VariableBinding {
        val entry = mib.higherEntry(oid) ?: return VariableBinding(oid, Null.endOfMibView)
        return VariableBinding(entry.key, entry.value)
    }

    private fun getBulk(request: PDU): PDU? {
        when (getBulkRefusal) {
            GetBulkRefusal.IGNORED -> return null
            GetBulkRefusal.GEN_ERR -> return error(PDU.genErr, 1)
            GetBulkRefusal.NO_SUCH_NAME -> return error(PDU.noSuchName, 1)
            null -> {}
        }
        if (request.maxRepetitions > maxBulkRepetitionsAnswered) return null
        val response = answer(emptyList())
        var cursors = request.variableBindings.map { it.oid }
        repeat(request.maxRepetitions) {
            val bindings = cursors.map { next(it) }
            bindings.forEach { response.add(it) }
            if (response.berLength > maxResponseSize) {
                repeat(bindings.size) { response.trim() }
                return response
            }
            if (bindings.all { it.variable == Null.endOfMibView }) return response
            when (getBulkAnomaly) {
                GetBulkAnomaly.STOPS_EARLY -> {
                    cursors.forEach { response.add(VariableBinding(it, Null.noSuchInstance)) }
                    return response
                }
                GetBulkAnomaly.GOES_BACKWARDS -> {
                    request.variableBindings.forEach {
                        response.add(VariableBinding(it.oid, Null.instance))
                    }
                    return response
                }
                null -> {}
            }
            cursors = bindings.map { it.oid }
        }
        return response
    }

    private fun set(request: PDU): PDU? {
        nextSetErrorStatus?.let {
            nextSetErrorStatus = null
            return error(it, 1)
        }
        request.variableBindings.forEachIndexed { index, binding ->
            val current = mib[binding.oid]
            when {
                binding.oid !in writable -> return error(PDU.notWritable, index + 1)
                current != null && current.syntax != binding.variable.syntax ->
                    return error(PDU.wrongType, index + 1)
            }
        }
        request.variableBindings.forEach { mib[it.oid] = it.variable }
        return fitOrTooBig(answer(request.variableBindings))
    }

    private fun fitOrTooBig(response: PDU): PDU? =
        when {
            response.berLength <= maxResponseSize -> response
            answersOversizedWithTooBig -> error(PDU.tooBig, 0)
            else -> null
        }

    private fun answer(bindings: List<VariableBinding>) =
        PDU().apply {
            type = PDU.RESPONSE
            bindings.forEach { add(it) }
        }

    private fun error(errorStatus: Int, errorIndex: Int) =
        PDU().apply {
            type = PDU.RESPONSE
            this.errorStatus = errorStatus
            this.errorIndex = errorIndex
        }

    enum class GetBulkAnomaly {
        STOPS_EARLY,
        GOES_BACKWARDS,
    }

    enum class GetBulkRefusal {
        IGNORED,
        GEN_ERR,
        NO_SUCH_NAME,
    }
}
