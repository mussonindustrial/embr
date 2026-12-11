package com.mussonindustrial.embr.snmp.agents.capabilities

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.BatchUnansweredWhereSinglesAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.LossAboveSize
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OnlySingleOidsAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.RequestCompleted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventHandler
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome

class SnmpAgentBatchLossDiagnosis : SnmpAgentEventHandler {

    private var largestAnsweredSize = 0
    private var mostAnsweredBindings = 0

    override val handlers =
        handlers(this) {
            on<RequestCompleted> {
                val response = (it.outcome as? RequestOutcome.Answered)?.response ?: return@on
                largestAnsweredSize = maxOf(largestAnsweredSize, response.berLength)
                mostAnsweredBindings = maxOf(mostAnsweredBindings, response.size())
            }
            on<BatchUnansweredWhereSinglesAnswered> {
                val isTooLarge = it.estimatedResponseSize > largestAnsweredSize
                val bindingsWereAnswered = mostAnsweredBindings >= it.bindings
                if (isTooLarge && bindingsWereAnswered) publish(LossAboveSize(largestAnsweredSize))
                else publish(OnlySingleOidsAnswered)
            }
        }
}
