package com.rethere.user;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

/** 정지한 계정으로 로그인했다. 로그인 회사가 보낸 오류와 섞이지 않게 종류를 따로 둔다. */
class BlockedException extends OAuth2AuthenticationException {

    private final int userId;

    BlockedException(int userId) {
        super("blocked");
        this.userId = userId;
    }

    int userId() {
        return userId;
    }
}
