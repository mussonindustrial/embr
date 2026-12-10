package com.mussonindustrial.embr.snmp.model

import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue

interface ObjectModel {

    val size: Int

    fun observe(result: OidValue<SnmpResult>): OidValue<DataValue>

    fun describe(oid: Oid): ObjectDescriptor?

    fun siblingDataType(oid: Oid): SnmpDataType?

    fun pin(oids: Collection<Oid>)

    fun unpin(oids: Collection<Oid>)
}

data class ObjectDescriptor(val dataType: SnmpDataType, val expectedSize: Int)
