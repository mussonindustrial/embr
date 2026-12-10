package com.mussonindustrial.embr.snmp.agents.scheduling

import java.time.Duration

data class SchedulerLimits(
    val maxInFlight: Int = 2,
    val minBackgroundInterval: Duration = Duration.ofMillis(100),
)
