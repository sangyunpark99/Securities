package com.sangyunpark99.exchangeserver.order.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;

@RestControllerAdvice
public class OrderExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(RejectedExecutionException.class)
    public ProblemDetail handleRejected(RejectedExecutionException e) {
        return rejected();
    }

    @ExceptionHandler(CompletionException.class)
    public ProblemDetail handleCompletion(CompletionException e) {
        if (e.getCause() instanceof RejectedExecutionException) {
            return rejected();
        }
        return matchingFailed();
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleMatchingFailure(Exception e) {
        return matchingFailed();
    }

    private static ProblemDetail rejected() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "주문이 많아 지금은 처리할 수 없습니다.");
    }

    private static ProblemDetail matchingFailed() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "주문을 처리하는 중 오류가 발생했습니다.");
    }
}
