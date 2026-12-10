package com.mussonindustrial.embr.reference

@PublishedApi internal const val OBJECT_INSTANCE_FIELD = "INSTANCE"

inline fun <reified T> ClassLoader.loadObject(className: String): T? {
    val candidate = Class.forName(className, false, this)
    if (!T::class.java.isAssignableFrom(candidate) || candidate.isInterface) {
        return null
    }
    return candidate.getField(OBJECT_INSTANCE_FIELD).get(null) as T
}
