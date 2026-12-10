package com.mussonindustrial.embr.snmp.model

import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue

interface ObjectModel {

    val oids: List<Oid>

    fun observe(result: OidValue<SnmpResult>): OidValue<DataValue>

    fun getDescriptors(oids: List<Oid>): List<Descriptor>

    sealed class Descriptor(val oid: Oid)

    class UnknownDescriptor(oid: Oid) : Descriptor(oid)

    class ValueDescriptor(oid: Oid, val snmpDataType: SnmpDataType, val expectedSize: Int) :
        Descriptor(oid)

    class TableColumnDescriptor(oid: Oid, val snmpDataType: SnmpDataType) : Descriptor(oid)

    class TableDescriptor(oid: Oid, val columns: List<TableColumnDescriptor>) : Descriptor(oid)
}

fun ObjectModel.dataTypeOf(oid: Oid): SnmpDataType? =
    (getDescriptors(listOf(oid)).single() as? ObjectModel.ValueDescriptor)?.snmpDataType
