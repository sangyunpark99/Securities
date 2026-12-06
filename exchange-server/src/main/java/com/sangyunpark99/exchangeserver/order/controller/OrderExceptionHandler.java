package com.sangyunpark99.exchangeserver.order.controller;

import com.sangyunpark99.exchangeserver.exception.ErrorCode;
import com.sangyunpark99.exchangeserver.exception.OrderException;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;

@RestControllerAdvice
public class OrderExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(OrderException.class)
    public ProblemDetail handleOrder(OrderException e) {
        return problem(e.getErrorCode());
    }

    @ExceptionHandler(RejectedExecutionException.class)
    public ProblemDetail handleRejected(RejectedExecutionException e) {
        return problem(ErrorCode.ORDER_REJECTED);
    }

    @ExceptionHandler(CompletionException.class)
    public ProblemDetail handleCompletion(CompletionException e) {
        Throwable cause = e.getCause();
        if (cause instanceof OrderException orderException) {
            return problem(orderException.getErrorCode());
        }
        if (cause instanceof RejectedExecutionException) {
            return problem(ErrorCode.ORDER_REJECTED);
        }
        return problem(ErrorCode.MATCHING_FAILED);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleMatchingFailure(Exception e) {
        return problem(ErrorCode.MATCHING_FAILED);
    }

    private static ProblemDetail problem(ErrorCode errorCode) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(errorCode.getStatus(), errorCode.getMessage());
        problemDetail.setProperty("code", errorCode.name());
        return problemDetail;
    }
}
