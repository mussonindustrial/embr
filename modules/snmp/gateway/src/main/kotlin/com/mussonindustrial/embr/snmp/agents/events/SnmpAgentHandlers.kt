package com.mussonindustrial.embr.snmp.agents.events

import kotlin.reflect.KClass

class SnmpAgentHandlers
private constructor(
    private val owner: Any,
    private val handlers: Map<KClass<out SnmpAgentEvent>, Output.(SnmpAgentEvent) -> Unit>,
) {
    val eventTypes: Set<KClass<out SnmpAgentEvent>>
        get() = handlers.keys

    fun handle(event: SnmpAgentEvent, output: Output) {
        val handle = handlers[event::class] ?: return
        synchronized(owner) {
            output.source = owner
            try {
                handle(output, event)
            } finally {
                output.source = null
            }
        }
    }

    class Builder internal constructor(private val owner: Any) {
        @PublishedApi
        internal val handlers =
            mutableMapOf<KClass<out SnmpAgentEvent>, Output.(SnmpAgentEvent) -> Unit>()

        inline fun <reified T : SnmpAgentEvent> on(noinline handle: Output.(T) -> Unit) {
            check(T::class !in handlers) { "A handler for ${T::class.simpleName} already exists." }
            handlers[T::class] = { event -> handle(this, event as T) }
        }

        internal fun build(): SnmpAgentHandlers = SnmpAgentHandlers(owner, handlers.toMap())
    }

    class Output internal constructor() {
        internal val changes = mutableListOf<SnmpAgentAdaptation>()
        internal val published = ArrayDeque<SnmpAgentEvent>()
        internal var source: Any? = null

        fun <T> update(state: SnmpAgentState<T>, value: T, because: String? = null): Boolean {
            check(state in owner().owns) {
                "${source?.javaClass?.simpleName} does not own ${state.key}."
            }
            val before = state.value
            if (before == value) return false
            state.value = value
            if (because != null) changes += SnmpAgentAdaptation(state.key, before, value, because)
            return true
        }

        fun changed(
            key: SnmpAgentStateKey,
            from: Any?,
            to: Any?,
            because: String,
            subject: Any? = null,
        ) {
            check(owner().owns.any { it.key == key }) {
                "${source?.javaClass?.simpleName} does not own $key."
            }
            changes += SnmpAgentAdaptation(key, from, to, because, subject)
        }

        private fun owner(): SnmpAgentStateOwner =
            checkNotNull(source as? SnmpAgentStateOwner) {
                "${source?.javaClass?.simpleName} owns no state."
            }

        fun publish(event: SnmpAgentEvent) {
            published += event
        }
    }

    companion object {
        fun handlers(owner: Any, build: Builder.() -> Unit): SnmpAgentHandlers =
            Builder(owner).apply(build).build()
    }
}
