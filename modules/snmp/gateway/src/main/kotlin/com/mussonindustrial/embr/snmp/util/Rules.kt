package com.mussonindustrial.embr.snmp.util

import kotlin.reflect.KClass

class Rules<S, O : Any> {

    @PublishedApi internal val rules = mutableMapOf<KClass<out O>, S.(O) -> Unit>()

    inline fun <reified T : O> on(noinline rule: S.(T) -> Unit) {
        check(T::class !in rules) { "There is already a rule for ${T::class.simpleName}." }
        rules[T::class] = { observation -> rule(observation as T) }
    }

    fun respond(scope: S, observation: O) {
        rules[observation::class]?.invoke(scope, observation)
    }
}

fun <S, O : Any> rules(build: Rules<S, O>.() -> Unit): Rules<S, O> = Rules<S, O>().apply(build)
