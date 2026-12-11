package com.mussonindustrial.embr.snmp.agents.objects

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateOwner
import com.mussonindustrial.embr.snmp.agents.values.SnmpDataType
import com.mussonindustrial.embr.snmp.model.Oid

interface ObjectModel : SnmpAgentStateOwner {

    val size: Int

    fun describe(oid: Oid): Descriptor?

    fun siblingDataType(oid: Oid): SnmpDataType?

    fun pin(oids: Collection<Oid>)

    fun unpin(oids: Collection<Oid>)

    data class Descriptor(val dataType: SnmpDataType, val expectedSize: Int)
}
