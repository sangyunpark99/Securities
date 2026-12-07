package com.sangyunpark99.securitiesserver.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    INVALID_EMAIL(HttpStatus.BAD_REQUEST, "이메일은 비어 있을 수 없습니다."),
    INVALID_NAME(HttpStatus.BAD_REQUEST, "이름은 비어 있을 수 없습니다."),
    INVALID_PASSWORD(HttpStatus.BAD_REQUEST, "비밀번호는 비어 있을 수 없습니다."),
    ACCOUNT_OWNER_REQUIRED(HttpStatus.BAD_REQUEST, "계좌 소유자는 비어 있을 수 없습니다."),
    INVALID_ACCOUNT_NUMBER(HttpStatus.BAD_REQUEST, "계좌 번호는 비어 있을 수 없습니다."),
    PASSWORD_TOO_LONG(HttpStatus.BAD_REQUEST, "비밀번호는 72바이트를 넘을 수 없습니다."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다."),
    ACCOUNT_NUMBER_GENERATION_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "계좌 번호를 생성하지 못했습니다."),
    ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "계좌를 찾을 수 없습니다."),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT, "다른 요청과 동시에 처리되어 반영하지 못했습니다. 다시 시도해 주세요."),
    INVALID_DEPOSIT_AMOUNT(HttpStatus.BAD_REQUEST, "입금액은 0보다 커야 합니다."),
    BALANCE_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "잔고가 허용 범위를 넘습니다."),
    ORDER_ACCOUNT_REQUIRED(HttpStatus.BAD_REQUEST, "주문 계좌는 비어 있을 수 없습니다."),
    INVALID_STOCK_CODE(HttpStatus.BAD_REQUEST, "종목 코드는 비어 있을 수 없습니다."),
    ORDER_SIDE_REQUIRED(HttpStatus.BAD_REQUEST, "매수/매도 구분은 비어 있을 수 없습니다."),
    INVALID_ORDER_QUANTITY(HttpStatus.BAD_REQUEST, "주문 수량은 0보다 커야 합니다."),
    INVALID_LIMIT_PRICE(HttpStatus.BAD_REQUEST, "지정가 주문의 가격은 0보다 커야 합니다."),
    INVALID_AMOUNT(HttpStatus.BAD_REQUEST, "금액은 0보다 커야 합니다."),
    ORDER_AMOUNT_OVERFLOW(HttpStatus.BAD_REQUEST, "주문 금액이 허용 범위를 넘습니다."),
    INSUFFICIENT_BALANCE(HttpStatus.BAD_REQUEST, "주문 가능 금액이 부족합니다."),
    RESERVED_AMOUNT_EXCEEDED(HttpStatus.INTERNAL_SERVER_ERROR, "묶인 금액보다 많이 풀 수 없습니다."),
    HOLDING_ACCOUNT_REQUIRED(HttpStatus.BAD_REQUEST, "보유 주식의 계좌는 비어 있을 수 없습니다."),
    INVALID_HOLDING_QUANTITY(HttpStatus.BAD_REQUEST, "주식 수량은 0보다 커야 합니다."),
    HOLDING_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "보유 수량이 허용 범위를 넘습니다."),
    INSUFFICIENT_HOLDINGS(HttpStatus.BAD_REQUEST, "매도 가능 수량이 부족합니다."),
    RESERVED_QUANTITY_EXCEEDED(HttpStatus.INTERNAL_SERVER_ERROR, "묶인 수량보다 많이 풀 수 없습니다."),
    INVALID_FILL_QUANTITY(HttpStatus.INTERNAL_SERVER_ERROR, "체결 수량이 남은 수량보다 많습니다."),
    ORDER_REJECTED_BY_EXCHANGE(HttpStatus.TOO_MANY_REQUESTS, "거래소가 주문을 받지 않았습니다. 잠시 후 다시 시도해 주세요."),
    EXCHANGE_REJECTED_ORDER(HttpStatus.BAD_REQUEST, "거래소가 주문을 거부했습니다."),
    EXCHANGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "거래소 응답을 받지 못했습니다. 주문 상태를 확인해 주세요.");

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
