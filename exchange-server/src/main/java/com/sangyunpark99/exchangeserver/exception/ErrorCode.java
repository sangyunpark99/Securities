package com.sangyunpark99.exchangeserver.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
    DUPLICATE_ORDER_ID(HttpStatus.CONFLICT, "이미 받은 주문 번호입니다."),
    ORDER_STORAGE_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "주문을 저장하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    ORDER_REJECTED(HttpStatus.TOO_MANY_REQUESTS, "주문이 많아 지금은 처리할 수 없습니다."),
    MATCHING_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "주문을 처리하는 중 오류가 발생했습니다.");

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
