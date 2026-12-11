package com.mussonindustrial.embr.snmp.opc.types

import com.mussonindustrial.embr.snmp.agents.values.SnmpDataType
import com.mussonindustrial.embr.snmp.agents.values.SnmpError
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.agents.values.SnmpValue
import com.mussonindustrial.embr.snmp.agents.values.SnmpWriteResult
import com.mussonindustrial.embr.snmp.opc.SnmpNamespace
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.ulong

val SnmpDataType.nodeId: NodeId
    get() =
        SnmpNamespace.nodeId(
            when (this) {
                SnmpDataType.NULL -> 0
                SnmpDataType.INT32 -> 1
                SnmpDataType.UINT32 -> 2
                SnmpDataType.OCTET_STRING -> 3
                SnmpDataType.OBJECT_IDENTIFIER -> 4
                SnmpDataType.IP_ADDRESS -> 5
                SnmpDataType.COUNTER32 -> 6
                SnmpDataType.COUNTER64 -> 7
                SnmpDataType.GAUGE32 -> 8
                SnmpDataType.TIME_TICKS -> 9
            },
        )

val SnmpDataType.parentType: NodeId
    get() =
        when (this) {
            SnmpDataType.NULL -> NodeIds.BaseDataType
            SnmpDataType.INT32 -> NodeIds.Int32
            SnmpDataType.UINT32,
            SnmpDataType.COUNTER32,
            SnmpDataType.GAUGE32,
            SnmpDataType.TIME_TICKS -> NodeIds.UInt32
            SnmpDataType.COUNTER64 -> NodeIds.UInt64
            SnmpDataType.OCTET_STRING,
            SnmpDataType.OBJECT_IDENTIFIER,
            SnmpDataType.IP_ADDRESS -> NodeIds.String
        }

fun SnmpValue.toVariant(): Variant =
    when (this) {
        is SnmpValue.Integer32 -> Variant(value)
        is SnmpValue.Unsigned32 -> Variant.ofUInt32(uint(value))
        is SnmpValue.Counter64 -> Variant.ofUInt64(ulong(value.toLong()))
        is SnmpValue.OctetString -> Variant.ofString(text)
        is SnmpValue.ObjectIdentifier -> Variant.ofString(value.numeric)
        is SnmpValue.IpAddress -> Variant.ofString(address)
        SnmpValue.Null -> Variant.NULL_VALUE
    }

fun SnmpResult.toDataValue(): DataValue =
    when (this) {
        is SnmpResult.Value -> DataValue(value.toVariant())
        SnmpResult.NotFound -> DataValue(StatusCodes.Bad_NotFound)
        is SnmpResult.AgentError -> DataValue(error.statusCode)
        SnmpResult.NoResponse -> DataValue(StatusCodes.Bad_CommunicationError)
    }

val SnmpError.statusCode: StatusCode
    get() =
        StatusCode(
            when (this) {
                SnmpError.NO_ERROR -> StatusCodes.Good
                SnmpError.TOO_BIG -> StatusCodes.Bad_ResponseTooLarge
                SnmpError.NO_SUCH_NAME -> StatusCodes.Bad_NotFound
                SnmpError.NO_CREATION,
                SnmpError.INCONSISTENT_NAME -> StatusCodes.Bad_NodeIdUnknown
                SnmpError.READ_ONLY,
                SnmpError.NOT_WRITABLE -> StatusCodes.Bad_NotWritable
                SnmpError.NO_ACCESS,
                SnmpError.AUTHORIZATION_ERROR -> StatusCodes.Bad_UserAccessDenied
                SnmpError.WRONG_TYPE,
                SnmpError.WRONG_LENGTH,
                SnmpError.WRONG_ENCODING -> StatusCodes.Bad_TypeMismatch
                SnmpError.BAD_VALUE,
                SnmpError.WRONG_VALUE,
                SnmpError.INCONSISTENT_VALUE -> StatusCodes.Bad_OutOfRange
                SnmpError.RESOURCE_UNAVAILABLE -> StatusCodes.Bad_ResourceUnavailable
                SnmpError.GEN_ERR,
                SnmpError.COMMIT_FAILED,
                SnmpError.UNDO_FAILED -> StatusCodes.Bad_InternalError
            },
        )

fun SnmpWriteResult.toStatusCode(): StatusCode =
    when (this) {
        SnmpWriteResult.Written -> StatusCode.GOOD
        is SnmpWriteResult.Rejected -> error.statusCode
        SnmpWriteResult.NoResponse -> StatusCode(StatusCodes.Bad_CommunicationError)
        SnmpWriteResult.NoWriteCommunity -> StatusCode(StatusCodes.Bad_WriteNotSupported)
        is SnmpWriteResult.InvalidValue -> StatusCode(StatusCodes.Bad_TypeMismatch)
    }
