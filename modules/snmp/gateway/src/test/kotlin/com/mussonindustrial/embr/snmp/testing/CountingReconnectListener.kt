package com.mussonindustrial.embr.snmp.testing

import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection

class CountingReconnectListener : SnmpAgentConnection.ReconnectListener {
    var reconnections = 0

    override fun onReconnected() {
        reconnections++
    }
}
