package com.rethere.global.domain;

/** 정해진 동안 할 수 있는 수를 넘었다. API는 429로 답한다. */
public class LimitExceededException extends RuntimeException {

    public LimitExceededException(String message) {
        super(message);
    }
}
