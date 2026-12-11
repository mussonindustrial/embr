package com.mussonindustrial.embr.snmp.agents.events

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.reflect.KClass

class SnmpAgentEventBus(val adaptations: SnmpAgentAdaptationLog) {

    private val handlersByEvent =
        ConcurrentHashMap<KClass<out SnmpAgentEvent>, CopyOnWriteArrayList<SnmpAgentEventHandler>>()
    private val owners = ConcurrentHashMap<SnmpAgentStateKey, SnmpAgentStateOwner>()

    fun stateOf(key: SnmpAgentStateKey): Any? =
        owners[key]?.owns?.firstOrNull { it.key == key }?.value

    fun register(handler: SnmpAgentEventHandler) {
        if (handler is SnmpAgentStateOwner) claim(handler)
        handler.handlers.eventTypes.forEach { type ->
            handlersByEvent.computeIfAbsent(type) { CopyOnWriteArrayList() } += handler
        }
    }

    fun publish(event: SnmpAgentEvent) {
        val output = SnmpAgentHandlers.Output()
        output.publish(event)
        while (output.published.isNotEmpty()) {
            val next = output.published.removeFirst()
            handlersByEvent[next::class]?.forEach { it.handlers.handle(next, output) }
        }
        output.changes.forEach { adaptations.record(it) }
    }

    private fun claim(owner: SnmpAgentStateOwner) =
        owner.owns
            .map { it.key }
            .forEach { key ->
                val other = owners.putIfAbsent(key, owner)
                check(other == null) { "$key is already owned by ${other!!.javaClass.simpleName}." }
            }
}
