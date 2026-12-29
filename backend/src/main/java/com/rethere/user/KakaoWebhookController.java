package com.rethere.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 사용자가 카카오에서 직접 연결을 끊으면 카카오가 부른다. 우리가 KakaoUnlink로 끊을 때는 부르지 않는다.
 * 로그인 없이 열려 있으므로 머리말의 어드민 키로 카카오인지 확인한다. 회원 번호가 주소에 남지 않게 POST만 받는다.
 * https://developers.kakao.com/docs/ko/kakaologin/callback
 */
@RestController
class KakaoWebhookController {

    static final String PATH = "/api/kakao/unlinked";
    private static final Logger log = LoggerFactory.getLogger(KakaoWebhookController.class);

    private final UserRepository users;
    private final String adminKey;

    KakaoWebhookController(UserRepository users, @Value("${rethere.kakao-admin-key}") String adminKey) {
        this.users = users;
        this.adminKey = adminKey;
    }

    /** 바로 지우지 않고 끊은 때만 적는다. 없는 사람이어도 카카오의 안내대로 200이다. 키가 다르면 401이다. */
    @PostMapping(PATH)
    void unlinked(@RequestHeader(name = HttpHeaders.AUTHORIZATION, defaultValue = "") String key,
            @RequestParam("user_id") String memberId) {
        // 앞에서부터 몇 글자가 맞는지 걸린 시간으로 알 수 없게 비교한다
        if (adminKey.isBlank() || !MessageDigest.isEqual(("KakaoAK " + adminKey).getBytes(StandardCharsets.UTF_8),
                key.getBytes(StandardCharsets.UTF_8))) {
            log.warn("카카오 웹훅의 키가 다르다");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        users.markUnlinked(memberId);
    }
}
