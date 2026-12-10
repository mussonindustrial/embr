package com.mussonindustrial.embr.snmp.model

import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.snmp4j.smi.Null
import org.snmp4j.smi.Variable

class ConcurrentObjectModel : ObjectModel {

    private val descriptors = ConcurrentHashMap<Oid, ObjectModel.Descriptor>()

    override val oids: List<Oid>
        get() = descriptors.keys.toList()

    override fun observe(result: OidValue<SnmpResult>): OidValue<DataValue> {
        val observed = result.value
        if (observed is SnmpResult.Value && observed.variable.revealsDataType()) {
            learnDataType(result.oid, observed.variable)
        }
        return BasicOidValue(result.oid, observed.toDataValue())
    }

    override fun getDescriptors(oids: List<Oid>): List<ObjectModel.Descriptor> {
        return oids.map { descriptors.getOrDefault(it, ObjectModel.UnknownDescriptor(it)) }
    }

    private fun learnDataType(oid: Oid, variable: Variable) {
        val dataType = SnmpDataType.of(variable) ?: return
        descriptors.compute(oid) { _, known ->
            val largestSize = max(variable.berLength, known.largestSizeObservedAs(dataType))
            ObjectModel.ValueDescriptor(oid, dataType, largestSize)
        }
    }

    private fun ObjectModel.Descriptor?.largestSizeObservedAs(dataType: SnmpDataType): Int {
        val valueDescriptor = this as? ObjectModel.ValueDescriptor ?: return 0
        if (valueDescriptor.snmpDataType != dataType) return 0
        return valueDescriptor.expectedSize
    }

    private fun Variable.revealsDataType(): Boolean = this !is Null
}
