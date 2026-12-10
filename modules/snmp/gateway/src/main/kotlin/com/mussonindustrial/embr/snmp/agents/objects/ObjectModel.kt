package com.mussonindustrial.embr.snmp.agents.objects

import com.mussonindustrial.embr.snmp.agents.requests.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue

interface ObjectModel {

    val size: Int

    fun observe(result: OidValue<SnmpResult>): OidValue<DataValue>

    fun describe(oid: Oid): Descriptor?

    fun siblingDataType(oid: Oid): SnmpDataType?

    fun pin(oids: Collection<Oid>)

    fun unpin(oids: Collection<Oid>)

    data class Descriptor(val dataType: SnmpDataType, val expectedSize: Int)
}
