package com.rethere.global.presentation;

import com.rethere.global.domain.DomainRuleViolationException;
import com.rethere.global.domain.InvalidValueException;
import com.rethere.global.domain.LimitExceededException;
import com.rethere.global.domain.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 도메인의 예외를 HTTP로 바꾼다. 응답의 모양은 ResponseStatusException을 던질 때와 같다. 여기 없는 예외는 받지 않는다. */
@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler
    ResponseEntity<Object> invalid(InvalidValueException e) {
        return problem(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<Object> notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, null);
    }

    @ExceptionHandler
    ResponseEntity<Object> violated(DomainRuleViolationException e) {
        return problem(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<Object> exceeded(LimitExceededException e) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
    }

    private static ResponseEntity<Object> problem(HttpStatus status, String detail) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }
}
