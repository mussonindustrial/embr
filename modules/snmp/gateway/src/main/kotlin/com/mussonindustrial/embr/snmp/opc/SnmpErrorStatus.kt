package com.mussonindustrial.embr.snmp.opc

import com.mussonindustrial.embr.snmp.agents.requests.SnmpError
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode

object SnmpErrorStatus {

    fun toStatusCode(error: SnmpError): StatusCode = StatusCode(toStatusCodeValue(error))

    private fun toStatusCodeValue(error: SnmpError): Long =
        when (error) {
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
        }
}
