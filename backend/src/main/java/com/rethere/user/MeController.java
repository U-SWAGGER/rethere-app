package com.rethere.user;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

    private final CurrentUser currentUser;
    private final UserRepository users;

    MeController(CurrentUser currentUser, UserRepository users) {
        this.currentUser = currentUser;
        this.users = users;
    }

    /** nickname은 가입을 끝내기 전에 null이다. providers는 연결한 로그인 회사(KAKAO, GOOGLE, NAVER)다. */
    record Me(Integer id, String nickname, boolean joined, boolean admin, List<String> providers) {
    }

    @GetMapping("/api/me")
    Me me() {
        User user = currentUser.get();
        return new Me(user.getId(), user.getNickname(), user.isJoined(), user.isAdmin(),
                users.findProviders(user.getId()));
    }

    record Rename(String nickname) {
    }

    /** 가입할 때와 같은 규칙으로 이름을 확인한다. */
    @PatchMapping("/api/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rename(@RequestBody Rename request) {
        users.rename(currentUser.get().getId(), SignupController.cleanNickname(request.nickname()));
    }
}
