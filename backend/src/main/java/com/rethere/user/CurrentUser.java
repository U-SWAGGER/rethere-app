package com.rethere.user;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 지금 요청을 보낸 사람. 컨트롤러와 서비스는 이것으로만 사용자를 얻는다.
 * 세션에는 우리 사용자 번호만 둔다 (Authentication의 이름). 부를 때마다 DB에서 읽어서
 * 관리자를 그만두거나 탈퇴하면 로그인해 있던 세션에도 바로 적용된다.
 */
@Component
public class CurrentUser {

    private final UserRepository users;

    CurrentUser(UserRepository users) {
        this.users = users;
    }

    /** 로그인하지 않았거나 탈퇴한 사람이면 예외를 던지고, 응답은 401이 된다. */
    public User get() {
        Authentication login = SecurityContextHolder.getContext().getAuthentication();
        if (login == null || login instanceof AnonymousAuthenticationToken) {
            throw new AuthenticationCredentialsNotFoundException("로그인하지 않았다");
        }
        return users.findById(Integer.valueOf(login.getName()))
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("없는 사용자다"));
    }
}
