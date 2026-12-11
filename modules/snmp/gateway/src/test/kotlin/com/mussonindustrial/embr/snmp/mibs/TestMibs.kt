package com.mussonindustrial.embr.snmp.mibs

val EXAMPLE_MIB =
    """
    EXAMPLE-MIB DEFINITIONS ::= BEGIN

    IMPORTS
        MODULE-IDENTITY, OBJECT-TYPE, NOTIFICATION-TYPE, Integer32, Counter32, enterprises
            FROM SNMPv2-SMI
        DisplayString, RowStatus, TEXTUAL-CONVENTION
            FROM SNMPv2-TC
        MODULE-COMPLIANCE, OBJECT-GROUP
            FROM SNMPv2-CONF;

    exampleMib MODULE-IDENTITY
        LAST-UPDATED "202401010000Z"
        ORGANIZATION "Example"
        CONTACT-INFO "nobody"
        DESCRIPTION "An example -- with dashes -- in it."
        REVISION "202401010000Z"
        DESCRIPTION "First."
        ::= { enterprises 99999 }

    PortState ::= TEXTUAL-CONVENTION
        STATUS current
        DESCRIPTION "A port's state."
        SYNTAX INTEGER { up(1), down(2), testing(3) }

    exampleObjects OBJECT IDENTIFIER ::= { exampleMib 1 }

    exampleName OBJECT-TYPE
        SYNTAX DisplayString (SIZE (0..64))
        MAX-ACCESS read-write
        STATUS current
        DESCRIPTION "A name."
        ::= { exampleObjects 1 }

    exampleTemperature OBJECT-TYPE
        SYNTAX Integer32 (-40..125)
        UNITS "degrees Celsius"
        MAX-ACCESS read-only
        STATUS current
        DESCRIPTION "A temperature."
        ::= { exampleObjects 2 }

    portTable OBJECT-TYPE
        SYNTAX SEQUENCE OF PortEntry
        MAX-ACCESS not-accessible
        STATUS current
        DESCRIPTION "Ports."
        ::= { exampleObjects 3 }

    portEntry OBJECT-TYPE
        SYNTAX PortEntry
        MAX-ACCESS not-accessible
        STATUS current
        DESCRIPTION "A port."
        INDEX { portIndex }
        ::= { portTable 1 }

    PortEntry ::= SEQUENCE {
        portIndex Integer32,
        portState PortState,
        portPackets Counter32,
        portRowStatus RowStatus
    }

    portIndex OBJECT-TYPE
        SYNTAX Integer32 (1..65535)
        MAX-ACCESS not-accessible
        STATUS current
        DESCRIPTION "Index."
        ::= { portEntry 1 }

    portState OBJECT-TYPE
        SYNTAX PortState
        MAX-ACCESS read-only
        STATUS current
        DESCRIPTION "State."
        ::= { portEntry 2 }

    portPackets OBJECT-TYPE
        SYNTAX Counter32
        MAX-ACCESS read-only
        STATUS current
        DESCRIPTION "Packets."
        ::= { portEntry 3 }

    portRowStatus OBJECT-TYPE
        SYNTAX RowStatus
        MAX-ACCESS read-create
        STATUS current
        DESCRIPTION "Row status."
        ::= { portEntry 4 }

    portStateChanged NOTIFICATION-TYPE
        OBJECTS { portState }
        STATUS current
        DESCRIPTION "A port changed state."
        ::= { exampleMib 2 0 1 }

    exampleCompliance MODULE-COMPLIANCE
        STATUS current
        DESCRIPTION "Compliance."
        MODULE -- this module
        MANDATORY-GROUPS { exampleGroup }
        OBJECT portRowStatus
        SYNTAX INTEGER { active(1) }
        MIN-ACCESS read-only
        DESCRIPTION "Read only is enough."
        ::= { exampleMib 3 1 }

    exampleGroup OBJECT-GROUP
        OBJECTS { exampleName, exampleTemperature, portState, portPackets, portRowStatus }
        STATUS current
        DESCRIPTION "Objects."
        ::= { exampleMib 3 2 }

    END
    """
        .trimIndent()

val LEGACY_MIB =
    """
    LEGACY-MIB DEFINITIONS ::= BEGIN

    IMPORTS
        enterprises, Counter FROM RFC1155-SMI
        OBJECT-TYPE FROM RFC-1212
        TRAP-TYPE FROM RFC-1215
        DisplayString FROM RFC1213-MIB
        LegacyLabel FROM LEGACY-TC-MIB;

    legacy OBJECT IDENTIFIER ::= { enterprises 88888 }

    legacyDescr OBJECT-TYPE
        SYNTAX DisplayString
        ACCESS read-only
        STATUS mandatory
        DESCRIPTION "A description."
        ::= { legacy 1 }

    legacyCount OBJECT-TYPE
        SYNTAX Counter
        ACCESS read-only
        STATUS mandatory
        ::= { legacy 2 }

    legacyTrap TRAP-TYPE
        ENTERPRISE legacy
        VARIABLES { legacyDescr }
        DESCRIPTION "A trap."
        ::= 1

    END
    """
        .trimIndent()

fun mibIndexOf(vararg sources: Pair<String, String>): MibIndex =
    MibCompiler.compileInMemory(sources.map { (id, text) -> MibSource.Text(id, text) })
