package com.mussonindustrial.embr.snmp.agents.requests

import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode

enum class SnmpError(
    val code: Int,
    val isRejectedBeforeApplying: Boolean,
    private val statusCodeValue: Long,
) {
    NO_ERROR(0, false, StatusCodes.Good),
    TOO_BIG(1, false, StatusCodes.Bad_ResponseTooLarge),
    NO_SUCH_NAME(2, true, StatusCodes.Bad_NotFound),
    BAD_VALUE(3, true, StatusCodes.Bad_OutOfRange),
    READ_ONLY(4, true, StatusCodes.Bad_NotWritable),
    GEN_ERR(5, false, StatusCodes.Bad_InternalError),
    NO_ACCESS(6, true, StatusCodes.Bad_UserAccessDenied),
    WRONG_TYPE(7, true, StatusCodes.Bad_TypeMismatch),
    WRONG_LENGTH(8, true, StatusCodes.Bad_TypeMismatch),
    WRONG_ENCODING(9, true, StatusCodes.Bad_TypeMismatch),
    WRONG_VALUE(10, true, StatusCodes.Bad_OutOfRange),
    NO_CREATION(11, true, StatusCodes.Bad_NodeIdUnknown),
    INCONSISTENT_VALUE(12, true, StatusCodes.Bad_OutOfRange),
    RESOURCE_UNAVAILABLE(13, true, StatusCodes.Bad_ResourceUnavailable),
    COMMIT_FAILED(14, false, StatusCodes.Bad_InternalError),
    UNDO_FAILED(15, false, StatusCodes.Bad_InternalError),
    AUTHORIZATION_ERROR(16, true, StatusCodes.Bad_UserAccessDenied),
    NOT_WRITABLE(17, true, StatusCodes.Bad_NotWritable),
    INCONSISTENT_NAME(18, true, StatusCodes.Bad_NodeIdUnknown);

    val statusCode: StatusCode
        get() = StatusCode(statusCodeValue)

    companion object {
        fun of(code: Int): SnmpError = entries.firstOrNull { it.code == code } ?: GEN_ERR
    }
}
