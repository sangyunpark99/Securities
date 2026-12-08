package com.sangyunpark99.securitiesserver.order.exchange;

import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

public class ExchangeRejectedException extends RuntimeException {

    private final HttpStatus status;

    public ExchangeRejectedException(HttpClientErrorException cause) {
        super(cause);
        this.status = HttpStatus.valueOf(cause.getStatusCode().value());
    }

    public boolean isTooManyRequests() {
        return status == HttpStatus.TOO_MANY_REQUESTS;
    }

    public boolean isConflict() {
        return status == HttpStatus.CONFLICT;
    }
}
