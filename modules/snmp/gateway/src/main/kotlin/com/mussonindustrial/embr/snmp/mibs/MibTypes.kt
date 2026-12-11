package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType

class MibTypes(
    private val modules: Map<String, MibModule>,
    private val typesByName: Map<String, List<MibModule>>,
) {
    fun resolve(module: MibModule, syntax: MibSyntax): Resolved? =
        resolve(module, syntax, MAX_DEPTH)

    private fun resolve(module: MibModule, syntax: MibSyntax, depth: Int): Resolved? {
        BASE_TYPES[syntax.type]?.let {
            return Resolved(it, syntax.enums, null)
        }
        if (depth == 0) return null
        val (owner, definition) = typeNamed(module, syntax.type) ?: return null
        val underlying = resolve(owner, definition.syntax, depth - 1) ?: return null
        return Resolved(
            underlying.dataType,
            syntax.enums.ifEmpty { underlying.enums },
            definition.displayHint ?: underlying.displayHint,
        )
    }

    private fun typeNamed(module: MibModule, name: String): Pair<MibModule, MibDefinition.Type>? {
        module.types[name]?.let {
            return module to it
        }
        module.imports[name]
            ?.let { modules[it] }
            ?.let { source ->
                source.types[name]?.let {
                    return source to it
                }
            }
        val candidates = typesByName[name].orEmpty()
        val owner =
            candidates.singleOrNull()
                ?: candidates.firstOrNull { it.source.startsWith(MibSource.BUNDLED_PREFIX) }
                ?: return null
        return owner to owner.types.getValue(name)
    }

    data class Resolved(
        val dataType: SnmpDataType,
        val enums: Map<Long, String>,
        val displayHint: String?,
    )

    private companion object {
        const val MAX_DEPTH = 8
        val BASE_TYPES =
            mapOf(
                "INTEGER" to SnmpDataType.INT32,
                "Integer32" to SnmpDataType.INT32,
                "Unsigned32" to SnmpDataType.UINT32,
                "Gauge32" to SnmpDataType.GAUGE32,
                "Gauge" to SnmpDataType.GAUGE32,
                "Counter32" to SnmpDataType.COUNTER32,
                "Counter" to SnmpDataType.COUNTER32,
                "Counter64" to SnmpDataType.COUNTER64,
                "TimeTicks" to SnmpDataType.TIME_TICKS,
                "IpAddress" to SnmpDataType.IP_ADDRESS,
                "NetworkAddress" to SnmpDataType.IP_ADDRESS,
                "OCTET STRING" to SnmpDataType.OCTET_STRING,
                "Opaque" to SnmpDataType.OCTET_STRING,
                "BITS" to SnmpDataType.OCTET_STRING,
                "BIT STRING" to SnmpDataType.OCTET_STRING,
                "OBJECT IDENTIFIER" to SnmpDataType.OBJECT_IDENTIFIER,
            )
    }
}
