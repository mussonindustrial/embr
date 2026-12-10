package com.mussonindustrial.embr.snmp.agents.requests.walk

import org.snmp4j.smi.VariableBinding

data class WalkResult(val leaves: List<VariableBinding>, val end: TraversalEnd)
