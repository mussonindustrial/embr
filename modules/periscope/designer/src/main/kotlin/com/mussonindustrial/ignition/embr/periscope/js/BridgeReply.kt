package com.mussonindustrial.ignition.embr.periscope.js

class BridgeReply(val id: String, val isSuccess: Boolean, val value: String) {

    companion object {
        fun fromArguments(arguments: Array<out Any?>): BridgeReply? {
            val id = arguments.getOrNull(0) as? String ?: return null
            val isSuccess = arguments.getOrNull(1) == true
            val value = arguments.getOrNull(2)?.toString().orEmpty()
            return BridgeReply(id, isSuccess, value)
        }
    }
}
