package com.rethere.global.domain;

/** 값은 맞지만 지금 상태에서는 규칙이 막는다. API는 409로 답한다. */
public class DomainRuleViolationException extends RuntimeException {

    public DomainRuleViolationException(String message) {
        super(message);
    }
}
