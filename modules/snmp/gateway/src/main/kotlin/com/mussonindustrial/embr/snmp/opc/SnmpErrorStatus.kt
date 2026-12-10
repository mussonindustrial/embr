package com.mussonindustrial.embr.snmp.opc

import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.snmp4j.PDU

object SnmpErrorStatus {

    fun toStatusCode(errorStatus: Int): StatusCode = StatusCode(toStatusCodeValue(errorStatus))

    fun isRejectedBeforeApplying(errorStatus: Int): Boolean =
        errorStatus in REJECTED_BEFORE_APPLYING

    private val REJECTED_BEFORE_APPLYING =
        setOf(
            PDU.noSuchName,
            PDU.badValue,
            PDU.readOnly,
            PDU.noAccess,
            PDU.wrongType,
            PDU.wrongLength,
            PDU.wrongEncoding,
            PDU.wrongValue,
            PDU.noCreation,
            PDU.inconsistentValue,
            PDU.resourceUnavailable,
            PDU.authorizationError,
            PDU.notWritable,
            PDU.inconsistentName,
        )

    private fun toStatusCodeValue(errorStatus: Int): Long =
        when (errorStatus) {
            PDU.noError -> StatusCodes.Good

            PDU.tooBig -> StatusCodes.Bad_ResponseTooLarge

            PDU.noSuchName -> StatusCodes.Bad_NotFound

            PDU.noCreation,
            PDU.inconsistentName -> StatusCodes.Bad_NodeIdUnknown

            PDU.readOnly,
            PDU.notWritable -> StatusCodes.Bad_NotWritable

            PDU.noAccess,
            PDU.authorizationError -> StatusCodes.Bad_UserAccessDenied

            PDU.wrongType,
            PDU.wrongLength,
            PDU.wrongEncoding -> StatusCodes.Bad_TypeMismatch

            PDU.badValue,
            PDU.wrongValue,
            PDU.inconsistentValue -> StatusCodes.Bad_OutOfRange

            PDU.resourceUnavailable -> StatusCodes.Bad_ResourceUnavailable

            else -> StatusCodes.Bad_InternalError
        }
}
