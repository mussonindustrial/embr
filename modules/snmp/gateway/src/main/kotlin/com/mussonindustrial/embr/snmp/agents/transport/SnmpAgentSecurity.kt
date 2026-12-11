package com.mussonindustrial.embr.snmp.agents.transport

import com.inductiveautomation.ignition.gateway.config.ValidationErrors
import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.configuration.SnmpAgentConfig
import org.snmp4j.Target
import org.snmp4j.smi.Address

interface SnmpAgentSecurity<C : SnmpAgentConfig> {

    fun validate(config: C, errors: ValidationErrors.Builder) {}

    fun readTarget(config: C, address: Address, context: DeviceContext): Target<Address>

    fun writeTarget(config: C, address: Address, context: DeviceContext): Target<Address>?
}
