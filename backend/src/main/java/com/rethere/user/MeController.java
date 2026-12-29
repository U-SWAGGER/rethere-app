package com.rethere.user;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

    private final CurrentUser currentUser;
    private final UserRepository users;
    private final Withdrawal withdrawal;
    private final KakaoUnlink kakao;

    MeController(CurrentUser currentUser, UserRepository users, Withdrawal withdrawal, KakaoUnlink kakao) {
        this.currentUser = currentUser;
        this.users = users;
        this.withdrawal = withdrawal;
        this.kakao = kakao;
    }

    /**
     * nickname은 가입을 끝내기 전에 null이다. providers는 연결한 로그인 회사(KAKAO, GOOGLE, NAVER)다.
     * mapConsent는 네이버 지도에, usageConsent는 이용 기록 분석에 동의했는가다.
     */
    record Me(Integer id, String nickname, boolean joined, boolean admin, List<String> providers,
            boolean mapConsent, boolean usageConsent) {
    }

    @GetMapping("/api/me")
    Me me() {
        User user = currentUser.get();
        return new Me(user.getId(), user.getNickname(), user.isJoined(), user.isAdmin(),
                users.findProviders(user.getId()), users.hasMapConsent(user.getId()),
                users.hasUsageConsent(user.getId()));
    }

    /** 네이버 지도를 쓰면 이용 정보가 네이버에 전달된다는 데 동의한다. */
    @PutMapping("/api/me/map-consent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void agreeToMap() {
        users.saveMapConsent(currentUser.get().getId(), Instant.now());
    }

    /** 동의한 적이 없어도 204다. */
    @DeleteMapping("/api/me/map-consent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelMap() {
        users.deleteMapConsent(currentUser.get().getId());
    }

    /** 연 화면의 종류를 세어도 된다고 동의한다 (ScreenVisitController). */
    @PutMapping("/api/me/usage-consent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void agreeToUsage() {
        users.saveUsageConsent(currentUser.get().getId(), Instant.now());
    }

    /** 동의한 적이 없어도 204다. 이미 센 수에는 누구인지가 없어서 빼지 못한다. */
    @DeleteMapping("/api/me/usage-consent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelUsage() {
        users.deleteUsageConsent(currentUser.get().getId());
    }

    record Rename(String nickname) {
    }

    /** 가입할 때와 같은 규칙으로 이름을 확인한다. */
    @PatchMapping("/api/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rename(@RequestBody Rename request) {
        users.rename(currentUser.get().getId(), SignupController.cleanNickname(request.nickname()));
    }

    /**
     * 탈퇴하고 로그아웃한다. 다른 기기의 로그인도 사용자가 없어져서 401이 된다. 그사이 여행이 바뀌었으면 409,
     * 카카오 연결을 끊지 못했으면 502다. 둘 다 아무것도 지우지 않았으니 다시 부르면 된다.
     */
    @DeleteMapping("/api/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(HttpServletRequest request) throws ServletException {
        int me = currentUser.get().getId();
        // 여행과 사용자를 잠근 채로 카카오를 기다리지 않게 먼저 부른다
        kakao.unlink(me);
        withdrawal.withdraw(me);
        request.logout();
    }
}
