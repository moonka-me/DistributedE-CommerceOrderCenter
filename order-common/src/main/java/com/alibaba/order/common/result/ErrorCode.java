package com.alibaba.order.common.result;

import java.util.Arrays;

public enum ErrorCode {
    SUCCESS(200, "success"),
    BAD_REQUEST(400, "bad request"),
    UNAUTHORIZED(401, "unauthorized"),
    FORBIDDEN(403, "forbidden"),
    NOT_FOUND(404, "not found"),
    CONFLICT(409, "conflict"),
    DEPENDENCY_UNAVAILABLE(503, "dependency unavailable"),
    SYSTEM_ERROR(500, "system error");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public static ErrorCode fromCode(int code) {
        return Arrays.stream(values())
            .filter(value -> value.code == code)
            .findFirst()
            .orElse(SYSTEM_ERROR);
    }
}
