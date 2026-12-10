package com.mussonindustrial.embr.snmp.model

interface ExtendedOid : Oid {
    val suffix: String?

    val hasSuffix: Boolean
        get() = suffix != null

    fun toIdentifier(): String {
        if (!hasSuffix) return numeric
        return "${numeric}/${suffix}"
    }
}

fun String.isOid(): Boolean =
    try {
        asExtendedOid()
        true
    } catch (_: IllegalArgumentException) {
        false
    }

fun String.asExtendedOid(): ExtendedOid {
    val parts = split("/", limit = 2)
    val suffix = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
    return NumericExtendedOid(NumericOid.parseArcs(parts[0]), suffix)
}

fun String?.nullOrExtendedOid(): ExtendedOid? = this?.asExtendedOid()
