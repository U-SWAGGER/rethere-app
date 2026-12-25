package com.rethere.user;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

    private final CurrentUser currentUser;

    MeController(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    /** nickname은 가입을 끝내기 전에 null이다. */
    record Me(Integer id, String nickname, boolean joined, boolean admin) {
    }

    @GetMapping("/api/me")
    Me me() {
        User user = currentUser.get();
        return new Me(user.getId(), user.getNickname(), user.isJoined(), user.isAdmin());
    }
}
