package com.mussonindustrial.embr.snmp.model

import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType

data class ObjectDescriptor(val dataType: SnmpDataType, val expectedSize: Int)
