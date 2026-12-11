package com.mussonindustrial.embr.snmp.util

import java.time.Duration

data class Backoff(val initial: Duration, val maximum: Duration, val wait: Duration = initial) {

    fun next(): Backoff = copy(wait = minOf(wait.multipliedBy(2), maximum))

    fun reset(): Backoff = copy(wait = initial)
}
