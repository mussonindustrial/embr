package com.mussonindustrial.embr.snmp.agents.requests

enum class SnmpError(val code: Int, val isRejectedBeforeApplying: Boolean) {
    NO_ERROR(0, false),
    TOO_BIG(1, false),
    NO_SUCH_NAME(2, true),
    BAD_VALUE(3, true),
    READ_ONLY(4, true),
    GEN_ERR(5, false),
    NO_ACCESS(6, true),
    WRONG_TYPE(7, true),
    WRONG_LENGTH(8, true),
    WRONG_ENCODING(9, true),
    WRONG_VALUE(10, true),
    NO_CREATION(11, true),
    INCONSISTENT_VALUE(12, true),
    RESOURCE_UNAVAILABLE(13, true),
    COMMIT_FAILED(14, false),
    UNDO_FAILED(15, false),
    AUTHORIZATION_ERROR(16, true),
    NOT_WRITABLE(17, true),
    INCONSISTENT_NAME(18, true);

    companion object {
        fun of(code: Int): SnmpError = entries.firstOrNull { it.code == code } ?: GEN_ERR
    }
}
