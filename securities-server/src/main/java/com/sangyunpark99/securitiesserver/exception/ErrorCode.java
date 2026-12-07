package com.sangyunpark99.securitiesserver.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    INVALID_EMAIL(HttpStatus.BAD_REQUEST, "이메일은 비어 있을 수 없습니다."),
    INVALID_NAME(HttpStatus.BAD_REQUEST, "이름은 비어 있을 수 없습니다."),
    INVALID_PASSWORD(HttpStatus.BAD_REQUEST, "비밀번호는 비어 있을 수 없습니다."),
    ACCOUNT_OWNER_REQUIRED(HttpStatus.BAD_REQUEST, "계좌 소유자는 비어 있을 수 없습니다."),
    INVALID_ACCOUNT_NUMBER(HttpStatus.BAD_REQUEST, "계좌 번호는 비어 있을 수 없습니다.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }
}
