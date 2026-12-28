package com.rethere.global.domain;

/** 받은 값이 틀렸다. API는 400으로 답한다. */
public class InvalidValueException extends RuntimeException {

    public InvalidValueException(String message) {
        super(message);
    }
}
