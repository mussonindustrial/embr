package com.mussonindustrial.embr.snmp.model

class NumericExtendedOid(arcs: IntArray, override val suffix: String?) :
    NumericOid(arcs), ExtendedOid
